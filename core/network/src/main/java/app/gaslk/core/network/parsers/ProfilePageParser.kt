package app.gaslk.core.network.parsers

import app.gaslk.core.model.*
import app.gaslk.core.network.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal data class ParsedProfilePage(
    val dashboard: DashboardSnapshot,
    val sessid: String?,
    val operationContext: BackendOperationContext,
)

class ProfilePageParser {
    private companion object {
        val EMAIL = Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
    }

    internal fun parse(html: String, pageUrl: HttpUrl): ParsedProfilePage {
        val doc = Jsoup.parse(html, pageUrl.toString())
        val profile = parseProfile(doc)
        val billingHistory = parseBillingHistory(doc)
        val balance = reconcileBalance(parseBalance(doc), billingHistory)
        val parsedMeters = parseMeters(doc, html)
        val equipment = parseEquipment(doc)
        val readings = parseReadings(doc)
        val receipts = parseReceipts(doc, pageUrl)
        val service = parseServiceCenter(doc)
        val appeals = parseAppeals(doc)
        val accounts = parseAccounts(doc, profile.accountNumber)
        val sessid = parseSessid(doc)
        val common = extractCommonOperationValues(doc, html, profile.accountNumber)
        val electronicReceipt = parseElectronicReceiptPreference(doc, profile.email)

        // Balance intentionally does not count as a compatibility marker. parseBalance()
        // returns a neutral zero balance when no balance markup exists, so using it as a
        // signal would make arbitrary HTML look like a valid authenticated profile page.
        val profileIdentity = !profile.accountNumber.isNullOrBlank() ||
            (!profile.address.isNullOrBlank() && (!profile.fullName.isNullOrBlank() || !profile.email.isNullOrBlank()))
        val meaningful = profileIdentity || parsedMeters.meters.isNotEmpty() || receipts.isNotEmpty() ||
            equipment.isNotEmpty() || readings.isNotEmpty() || accounts.isNotEmpty() || service != null ||
            appeals.isNotEmpty()
        if (!meaningful) throw BackendCompatibilityException(
            "Profile HTML does not match ${BackendConfig.compatibilityVersion}",
        )

        return ParsedProfilePage(
            dashboard = DashboardSnapshot(
                profile = profile,
                balance = balance,
                billingHistory = billingHistory,
                meters = parsedMeters.meters,
                equipment = equipment,
                readings = readings,
                receipts = receipts,
                serviceCenter = service,
                appeals = appeals,
                accounts = accounts,
                electronicReceipt = electronicReceipt,
            ),
            sessid = sessid,
            operationContext = BackendOperationContext(
                accountNumber = profile.accountNumber,
                meters = parsedMeters.contexts.mapNotNull { (key, meter) ->
                    val abonent = meter.abonentUuid ?: common.abonentUuid
                    val token = meter.payToken ?: common.payToken
                    if (abonent.isNullOrBlank()) null
                    else key to MeterOperationContext(meter.equipmentUuid, abonent, token.orEmpty())
                }.toMap(),
                payment = common.paymentContext(),
                accounts = AccountOperationContext(
                    userId = common.userId,
                    primaryAccountNumber = common.primaryAccountNumber,
                    payToken = common.payToken,
                    deleteTargets = accounts.mapNotNull { account ->
                        findDeleteTarget(doc, account.number)?.let { account.number to it }
                    }.toMap(),
                ),
                electronicReceipt = common.electronicReceiptContext(electronicReceipt?.email ?: profile.email),
            ),
        )
    }

    private fun parseProfile(doc: Document): UserProfile {
        val p = ParserSupport
        val address = p.labelValue(doc, listOf("Адрес")) ?: regexAfter(doc.text(), "Адрес")
        val fio = p.labelValue(doc, listOf("ФИО")) ?: regexAfter(doc.text(), "ФИО")
        val email = p.labelValue(doc, listOf("E-mail", "Email", "Электронная почта"))
            ?.let { EMAIL.find(it)?.value }
            ?: doc.selectFirst("input[type=email][value]")?.attr("value")?.takeIf { EMAIL.matches(it.trim()) }?.trim()
            ?: subscriberScopedEmail(doc)
        val account = doc.selectFirst(".dropdown-item.active[data-account]")?.attr("data-account")?.takeIf { it.matches(Regex("\\d{12}")) }
            ?: p.labelValue(doc, listOf("Номер ЛС", "№ лицевого счета", "Номер лицевого счета"))
            ?.let(::extractAccount)
            ?: Regex("(?<!\\d)\\d{12}(?!\\d)").find(doc.text())?.value
        val area = p.labelValue(doc, listOf("Общая площадь"))?.let(p::parseDouble)
        val residents = p.labelValue(doc, listOf("Кол-во проживающих", "Количество проживающих"))
            ?.let(p::parseDouble)?.toInt()
        return UserProfile(fio, email, address, account, area, residents)
    }

    /**
     * Free-text fallback limited to profile blocks. Footer, header and mailto links carry the
     * organisation's support address, which must never be used as the subscriber's e-mail for
     * electronic receipts.
     */
    private fun subscriberScopedEmail(doc: Document): String? {
        val scopes = doc.select(".profile-info, .user-info, .account-info, .profile, .personal-data, .lk-profile")
        return scopes.asSequence()
            .filter { it.closest("footer, header, nav") == null }
            .mapNotNull { EMAIL.find(it.text())?.value }
            .firstOrNull()
    }

    private fun parseBalance(doc: Document): Balance {
        val p = ParserSupport
        val text = doc.text()
        val headlinePair = listOf(
            "переплата" to BalanceKind.OVERPAYMENT,
            "задолженность" to BalanceKind.DEBT,
            "долг" to BalanceKind.DEBT,
        ).firstNotNullOfOrNull { (label, kind) ->
            Regex("(?i)${Regex.escape(label)}\\s*([-+]?\\s*[\\d ,]+(?:[.,]\\d+)?)\\s*р")
                .find(ParserSupport.normalizeSigns(text))?.let { m -> MoneyAmount(p.parseDouble(m.groupValues[1]) ?: 0.0) to kind }
        }
        val debtStart = findMoneyAfter(text, "Долг на начало")
        val accrued = findMoneyAfter(text, "Начислено")
        val paid = findMoneyAfter(text, "Оплачено")
        // Section pages (readings, receipts, accounts) have no settlement block. Reporting them
        // as a confirmed zero balance used to overwrite a real debt in the merged cache and in
        // the widget, so "nothing found" stays null/UNKNOWN.
        val reported = headlinePair != null || debtStart != null || accrued != null || paid != null
        val headline = headlinePair?.first
            ?: debtStart?.takeIf { it.rubles != 0.0 }
            ?: if (reported) MoneyAmount(0.0) else null
        val kind = headlinePair?.second ?: when {
            headline == null -> BalanceKind.UNKNOWN
            headline.rubles == 0.0 -> BalanceKind.ZERO
            else -> BalanceKind.UNKNOWN
        }
        return Balance(headline, kind, debtStart, accrued, paid)
    }

    /** The first ledger row is the cabinet's current-period authoritative closing balance. */
    private fun reconcileBalance(parsed: Balance, history: List<BillingHistoryEntry>): Balance {
        val current = history.firstOrNull() ?: return parsed
        val closing = current.closingBalance ?: return parsed
        val kind = when {
            closing.rubles > 0.005 -> BalanceKind.OVERPAYMENT
            closing.rubles < -0.005 -> BalanceKind.DEBT
            else -> BalanceKind.ZERO
        }
        return parsed.copy(
            headline = MoneyAmount(kotlin.math.abs(closing.rubles)),
            headlineKind = kind,
            debtAtPeriodStart = current.openingBalance,
            accrued = current.accrued,
            paid = current.paid,
        )
    }

    /**
     * The current cabinet prints a settlement ledger directly on the main page.  It is not safe
     * to reconstruct this from the headline balance: adjustments and payments may be posted on
     * different dates.  Headers are resolved by name because the responsive layout changes their
     * order on a phone.
     */
    private fun parseBillingHistory(doc: Document): List<BillingHistoryEntry> {
        val table = doc.select("table").firstOrNull { candidate ->
            val headers = ParserSupport.rows(candidate).firstOrNull().orEmpty()
                .joinToString(" ").lowercase().replace('ё', 'е')
            headers.contains("период") &&
                headers.contains("баланс на начало") &&
                headers.contains("начис") &&
                headers.contains("оплачен") &&
                headers.contains("баланс на конец")
        } ?: return emptyList()
        val rows = ParserSupport.rows(table)
        if (rows.size < 2) return emptyList()
        val headers = rows.first().map { ParserSupport.clean(it).lowercase().replace('ё', 'е') }
        fun column(vararg needles: String) = headers.indexOfFirst { header -> needles.all { header.contains(it) } }
        val periodIndex = column("период")
        val openingIndex = column("баланс", "начало")
        val accruedIndex = column("начис")
        val volumeIndex = headers.indexOfFirst { it.contains("объем") || it.contains("объём") }
        val paidIndex = column("оплачен")
        val closingIndex = column("баланс", "конец")
        if (periodIndex < 0 || closingIndex < 0) return emptyList()

        return rows.drop(1).mapNotNull { row ->
            val period = row.getOrNull(periodIndex)?.let(ParserSupport::clean).orEmpty()
            if (period.isBlank() || !period.any(Char::isDigit)) return@mapNotNull null
            BillingHistoryEntry(
                period = period,
                openingBalance = openingIndex.takeIf { it >= 0 }?.let { row.getOrNull(it) }?.let(::moneyFromCell),
                accrued = accruedIndex.takeIf { it >= 0 }?.let { row.getOrNull(it) }?.let(::moneyFromCell),
                volumeM3 = volumeIndex.takeIf { it >= 0 }?.let { row.getOrNull(it) }?.let(::numberFromCell),
                paid = paidIndex.takeIf { it >= 0 }?.let { row.getOrNull(it) }?.let(::moneyFromCell),
                closingBalance = row.getOrNull(closingIndex)?.let(::moneyFromCell),
            )
        }
    }

    private fun moneyFromCell(value: String?): MoneyAmount? = value
        ?.let(ParserSupport::clean)
        ?.let(::numberFromCell)
        ?.let(::MoneyAmount)

    private fun numberFromCell(value: String?): Double? = value
        ?.let(ParserSupport::normalizeSigns)
        ?.replace(Regex("[^0-9,.-]"), "")
        ?.takeIf { it.isNotBlank() && it != "-" }
        ?.let(ParserSupport::parseDouble)

    private data class ParsedMeters(
        val meters: List<GasMeter>,
        val contexts: Map<String, RawMeterContext>,
    )

    private data class RawMeterContext(
        val equipmentUuid: String,
        val abonentUuid: String?,
        val payToken: String?,
    )

    private fun parseMeters(doc: Document, html: String): ParsedMeters {
        val newCards = doc.select(".meter-reading-card")
        if (newCards.isNotEmpty()) {
            val meters = mutableListOf<GasMeter>()
            val contexts = linkedMapOf<String, RawMeterContext>()
            newCards.forEachIndexed { index, card ->
                val form = card.selectFirst("form.reading-form") ?: return@forEachIndexed
                val uuid = Regex("submitMeterReading\\s*\\(\\s*event\\s*,\\s*['\\\"]([0-9A-Za-z-]{8,})['\\\"]")
                    .find(form.attr("onsubmit"))?.groupValues?.getOrNull(1)
                    ?: return@forEachIndexed
                val abonent = form.selectFirst("input[name=abonentUuid]")?.attr("value")?.takeIf { it.isNotBlank() }
                    ?: return@forEachIndexed
                val labels = card.select(".meter-detail").associate { item ->
                    ParserSupport.clean(item.selectFirst(".meter-label")?.text()).lowercase() to
                        ParserSupport.clean(item.selectFirst(".meter-value")?.text())
                }
                val key = uniqueKey(stableMeterKey(uuid, index), index, contexts.keys + meters.map { it.operationKey })
                val verify = labels.entries.firstOrNull { it.key.contains("поверк") }?.value
                meters += GasMeter(
                    operationKey = key,
                    name = labels.entries.firstOrNull { it.key.contains("тип") }?.value?.ifBlank { "Счётчик газа" } ?: "Счётчик газа",
                    serialNumber = labels.entries.firstOrNull { it.key.contains("номер") }?.value,
                    nextVerificationDate = ParserSupport.parseDate(verify),
                    lastReading = scriptMeterLastReading(html, uuid) ?: parseLatestReading(card),
                )
                contexts[key] = RawMeterContext(uuid, abonent, "")
            }
            return ParsedMeters(meters, contexts)
        }
        // The backend may render several visually identical cards. Hidden equipment UUID inputs
        // are the reliable boundary: using the visible name as a distinct key used to collapse
        // multiple generic meters into a single item.
        val markerCards = doc
            .select("input[name=equipmUuid], *[data-equipmuuid]")
            .mapNotNull(::meterCardForMarker)
            .distinctBy { it.cssSelector() }

        val candidates = doc.getAllElements().filter { el ->
            val text = ParserSupport.clean(el.text())
            text.contains("Последние переданные показания", true) &&
                (text.contains("Счетчик", true) || text.contains("Счётчик", true)) &&
                text.length < 1800
        }
        val fallbackCards = candidates.filter { candidate ->
            candidate.children().none { child ->
                ParserSupport.clean(child.text()).contains("Последние переданные показания", true)
            }
        }.distinctBy { it.cssSelector() }
        val cards = markerCards.ifEmpty { fallbackCards }

        val meters = mutableListOf<GasMeter>()
        val contexts = linkedMapOf<String, RawMeterContext>()

        cards.forEachIndexed { index, card ->
            val text = ParserSupport.clean(card.text())
            val name = Regex("(?i)(?:^|\\s)(VIZAR|[A-ZА-ЯЁ][A-ZА-ЯЁ0-9.-]{2,})\\s+(?:Сч[её]тчик|Счетчик)")
                .find(text)?.groupValues?.get(1) ?: "Счётчик газа"
            val serial = extractMeterSerial(text)
            val verify = Regex("(?i)(?:следующ(?:ей|ая)\\s+поверк[^:]*:)\\s*(\\d{2}\\.\\d{2}\\.\\d{4})")
                .find(text)?.groupValues?.get(1)
            val last = parseLatestReading(card)

            val root = nearestOperationRoot(card)
            val equipmentUuid = namedValue(root, html, "equipmUuid") ?: namedValue(doc, html, "equipmUuid")
            val operationKey = uniqueKey(stableMeterKey(equipmentUuid, index), index, meters.map { it.operationKey }.toSet())
            meters += GasMeter(
                operationKey = operationKey,
                name = name,
                serialNumber = serial,
                nextVerificationDate = ParserSupport.parseDate(verify),
                lastReading = last,
            )
            if (!equipmentUuid.isNullOrBlank()) {
                contexts[operationKey] = RawMeterContext(
                    equipmentUuid = equipmentUuid,
                    abonentUuid = namedValue(root, html, "abonentUuid") ?: namedValue(doc, html, "abonentUuid"),
                    payToken = namedValue(root, html, "payToken") ?: namedValue(doc, html, "payToken"),
                )
            }
        }

        return ParsedMeters(meters = meters, contexts = contexts)
    }

    /**
     * Meter keys are derived from the backend equipment id instead of the card position. A page
     * refreshed between "confirm" and "send" may list meters in another order; an index-based
     * key then pointed the confirmed value at a different meter. The raw UUID never reaches UI.
     */
    private fun stableMeterKey(equipmentUuid: String?, index: Int): String {
        val id = equipmentUuid?.trim()?.takeIf { it.isNotEmpty() } ?: return "meter-$index"
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8))
        return "meter-" + digest.take(8).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun uniqueKey(candidate: String, index: Int, used: Set<String>): String =
        if (candidate in used) "$candidate-$index" else candidate

    /** Reads `last_reading` from the JSON object of the meter, wherever the key sits inside it. */
    private fun scriptMeterLastReading(html: String, equipmentUuid: String): Double? {
        val objectPattern = Regex(
            "\\{[^{}]*?[\"']?uuid[\"']?\\s*:\\s*[\"']${Regex.escape(equipmentUuid)}[\"'][^{}]*?\\}",
            RegexOption.IGNORE_CASE,
        )
        val body = objectPattern.find(html)?.value ?: return null
        val raw = Regex(
            "[\"']?last_?reading[\"']?\\s*:\\s*[\"']?\\s*([-+]?\\d[\\d \\u00A0]*(?:[.,]\\d+)?)",
            RegexOption.IGNORE_CASE,
        ).find(body)?.groupValues?.getOrNull(1) ?: return null
        return raw.replace(" ", "").replace("\u00A0", "").replace(',', '.').toDoubleOrNull()
    }

    private fun meterCardForMarker(marker: Element): Element? {
        var current = marker.parent()
        repeat(7) {
            val candidate = current ?: return@repeat
            val text = ParserSupport.clean(candidate.text())
            val markerCount = candidate
                .select("input[name=equipmUuid], *[data-equipmuuid]")
                .size
            if (
                markerCount == 1 &&
                text.contains("Последние переданные показания", true) &&
                text.length < 1800
            ) {
                return candidate
            }
            current = candidate.parent()
        }
        return null
    }

    private fun parseLatestReading(card: Element): Double? {
        val label = "Последние переданные показания"
        val labeledElements = card.getAllElements().filter {
            ParserSupport.clean(it.ownText()).contains(label, ignoreCase = true)
        }
        labeledElements.forEach { element ->
            val ownText = ParserSupport.clean(element.ownText())
            val inlineTail = ownText.substringAfterIgnoreCase(label).trim(' ', ':')
            parseReadingScalar(inlineTail)?.let { return it }

            // Jsoup may concatenate adjacent inline nodes without a separator (for example,
            // a period marker "23" followed by the actual reading "732"). Read the sibling
            // nodes individually before falling back to flattened parent text.
            val valueSiblings = generateSequence(element.nextElementSibling()) {
                it.nextElementSibling()
            }.takeWhile { sibling ->
                !sibling.tagName().equals("input", ignoreCase = true) &&
                    !ParserSupport.clean(sibling.ownText()).contains(label, ignoreCase = true)
            }.take(6).toList()
            valueSiblings.firstOrNull { sibling ->
                sibling.tagName() in setOf("strong", "b") ||
                    sibling.classNames().any { className ->
                        className.contains("reading", ignoreCase = true) ||
                            className.contains("value", ignoreCase = true) ||
                            className.contains("pokaz", ignoreCase = true)
                    }
            }?.let { sibling ->
                parseReadingScalar(sibling.ownText())?.let { return it }
            }
            valueSiblings.asSequence()
                .mapNotNull { sibling -> parseReadingScalar(sibling.ownText()) }
                .lastOrNull()
                ?.let { return it }

            val parentTail = ParserSupport.clean(element.parent()?.text())
                .substringAfterIgnoreCase(label)
                .take(80)
            parseReadingScalar(parentTail)?.let { return it }
        }

        val flattenedTail = ParserSupport.clean(card.text())
            .substringAfterIgnoreCase(label)
            .take(80)
        return parseReadingScalar(flattenedTail)
    }

    private fun String.substringAfterIgnoreCase(delimiter: String): String {
        val index = indexOf(delimiter, ignoreCase = true)
        return if (index < 0) "" else substring(index + delimiter.length)
    }

    /**
     * Reading values are not grouped with thousands separators in the CHMNG form. If adjacent
     * markup is flattened to "23 732", taking the last numeric token preserves the actual 732
     * instead of joining unrelated DOM values into the fabricated 23732.
     */
    private fun parseReadingScalar(text: String?): Double? = Regex("[-+]?\\d+(?:[.,]\\d+)?")
        .findAll(ParserSupport.clean(text))
        .lastOrNull()
        ?.value
        ?.replace(',', '.')
        ?.toDoubleOrNull()

    private fun nearestOperationRoot(element: Element): Element {
        var current: Element? = element
        repeat(5) {
            val candidate = current ?: return@repeat
            val names = candidate.select("input[name],*[data-pay-token],*[data-paytoken],*[data-equipmuuid]")
                .map { it.attr("name") + it.attributes().asList().joinToString { a -> a.key } }
                .joinToString(" ")
            if (names.contains("equipmUuid", true) || names.contains("payToken", true)) return candidate
            current = candidate.parent()
        }
        return element
    }

    private fun parseEquipment(doc: Document): List<GasEquipment> {
        val table = ParserSupport.tableByHeading(doc, "Установленное оборудование")
            ?: doc.select("table").firstOrNull {
                val text = ParserSupport.clean(it.text())
                text.contains("Поверка", true) &&
                    (text.contains("Тип", true) || text.contains("Модель", true) || text.contains("Название", true))
            }
            ?: return emptyList()

        val rows = ParserSupport.rows(table)
        if (rows.isEmpty()) return emptyList()
        val headers = rows.first().map { normalizeHeader(it) }
        fun indexOf(vararg needles: String): Int = headers.indexOfFirst { header ->
            needles.any { needle -> header.contains(normalizeHeader(needle)) }
        }

        val nameIndex = indexOf("название", "модель", "марка").takeIf { it >= 0 } ?: 0
        val typeIndex = indexOf("тип").takeIf { it >= 0 }
        val serialIndex = indexOf(
            "номер счетчика",
            "номер счётчика",
            "№ счетчика",
            "№ счётчика",
            "серийный номер",
            "заводской номер",
            "номер пу",
            "№ пу",
        ).takeIf { it >= 0 }
        val verificationIndex = indexOf("поверка", "следующая поверка", "дата поверки").takeIf { it >= 0 }

        return rows.drop(1).mapNotNull { row ->
            if (row.all { it.isBlank() }) return@mapNotNull null
            val name = row.getOrNull(nameIndex)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val type = typeIndex?.let(row::getOrNull)?.trim()?.takeIf { it.isNotBlank() }
            val serialFromColumn = serialIndex
                ?.let(row::getOrNull)
                ?.let(::cleanSerialCell)
                ?.takeIf { it.isNotBlank() }
            val serial = serialFromColumn ?: extractMeterSerial(row.joinToString(" "))
            val date = verificationIndex
                ?.let(row::getOrNull)
                ?.let(ParserSupport::parseDate)
                ?.takeUnless { it.year == 1 }
                ?: row.asSequence()
                    .mapNotNull(ParserSupport::parseDate)
                    .firstOrNull()
                    ?.takeUnless { it.year == 1 }
            GasEquipment(name, type, date, serial)
        }
    }

    private fun extractMeterSerial(text: String): String? {
        val patterns = listOf(
            Regex("(?i)(?:№\\s*(?:сч[её]тчика)?|серийн(?:ый|ого)\\s*(?:№|номер)?|заводск(?:ой|ого)\\s*(?:№|номер)?|N)[\\s:#-]*([A-ZА-ЯЁ0-9-]{4,})"),
            Regex("(?i)\\b(?:SN|S/N)[\\s:#-]*([A-Z0-9-]{4,})"),
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf(::looksLikeSerial)
        }
    }

    private fun cleanSerialCell(value: String): String {
        val cleaned = ParserSupport.clean(value)
            .replace(Regex("(?i)^(?:№|N|SN|S/N|серийн(?:ый|ого)\\s*(?:№|номер)?|заводск(?:ой|ого)\\s*(?:№|номер)?)[\\s:#-]*"), "")
            .trim()
        return cleaned.takeIf(::looksLikeSerial).orEmpty()
    }

    private fun looksLikeSerial(value: String): Boolean {
        val normalized = value.trim()
        if (normalized.length !in 4..32) return false
        if (!normalized.matches(Regex("[A-Za-zА-Яа-яЁё0-9-]+"))) return false
        if (normalized.matches(Regex("\\d{2}\\.\\d{2}\\.\\d{4}"))) return false
        return true
    }

    private fun normalizeHeader(value: String): String = ParserSupport.clean(value)
        .lowercase()
        .replace('ё', 'е')
        .replace(Regex("[^a-zа-я0-9№]+"), " ")
        .trim()

    private fun parseReadings(doc: Document): List<MeterReading> {
        val table = doc.select("table.history-table").firstOrNull { it.text().contains("Показания", true) && it.text().contains("Дата", true) }
            ?: ParserSupport.tableByHeading(doc, "История показаний")
            ?: doc.select("table").firstOrNull { table ->
                val text = ParserSupport.clean(table.text())
                text.contains("Показание", true) && text.contains("Дата", true) &&
                    (text.contains("Счетчик", true) || text.contains("Счётчик", true))
            }
            ?: return emptyList()

        val rows = ParserSupport.rows(table)
        if (rows.size < 2) return emptyList()
        val headers = rows.first().map(::normalizeHeader)
        fun indexOf(vararg needles: String): Int = headers.indexOfFirst { header ->
            needles.any { needle -> header.contains(normalizeHeader(needle)) }
        }

        val meterIndex = indexOf("счетчик", "счётчик", "прибор", "модель").takeIf { it >= 0 }
        val dateIndex = indexOf("дата", "период").takeIf { it >= 0 } ?: 1
        val valueIndex = headers.indexOfFirst { header ->
            header.contains("показан") && !header.contains("расход")
        }.takeIf { it >= 0 } ?: 2
        val consumptionIndex = indexOf("расход", "потреблен").takeIf { it >= 0 }
        val statusIndex = indexOf("статус", "состояние").takeIf { it >= 0 }
        val sourceIndex = indexOf("источник", "способ").takeIf { it >= 0 }

        return rows.drop(1).mapNotNull { row ->
            if (row.all { it.isBlank() }) return@mapNotNull null
            val value = parseReadingScalar(row.getOrNull(valueIndex))
            val date = ParserSupport.parseDate(row.getOrNull(dateIndex))
            if (value == null && date == null) return@mapNotNull null
            MeterReading(
                meterName = meterIndex?.let(row::getOrNull)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Счётчик газа",
                date = date,
                value = value,
                consumption = consumptionIndex?.let(row::getOrNull)?.let(::parseReadingScalar),
                status = statusIndex?.let(row::getOrNull),
                source = sourceIndex?.let(row::getOrNull),
            )
        }
    }

    private fun parseReceipts(doc: Document, pageUrl: HttpUrl): List<Receipt> {
        val months = doc.select(".month-item").mapNotNull { item ->
            val date = Regex("(20\\d{2}-\\d{2})")
                .find(item.selectFirst("button[onclick*=downloadReceipt]")?.attr("onclick").orEmpty())
                ?.groupValues?.getOrNull(1) ?: return@mapNotNull null
            val label = ParserSupport.clean(item.selectFirst(".month-name")?.text()).ifBlank { date }
            val account = doc.selectFirst(".dropdown-item.active[data-account]")?.attr("data-account")
                ?.takeIf { it.matches(Regex("\\d{12}")) } ?: return@mapNotNull null
            Receipt(label, "gaslk-receipt://month/$date?account=$account", "Квитанция-$date-$account.pdf")
        }
        if (months.isNotEmpty()) return months.distinctBy { it.url }
        return doc.select("a[href]").mapNotNull { a ->
            val href = a.attr("href")
            if (!href.contains(".pdf", ignoreCase = true)) return@mapNotNull null
            val absolute = pageUrl.resolve(href)?.toString() ?: return@mapNotNull null
            val rowText = ParserSupport.clean(a.closest("tr")?.text())
            val label = rowText.takeIf { it.isNotBlank() } ?: ParserSupport.clean(a.text()).ifBlank { "Квитанция" }
            val cleanLabel = label.substringBefore("Скачать", label).trim()
            val fileName = absolute.substringAfterLast('/').substringBefore('?').takeIf { it.endsWith(".pdf", true) }
            Receipt(cleanLabel, absolute, fileName)
        }.distinctBy { it.url }
    }

    private fun parseElectronicReceiptPreference(doc: Document, profileEmail: String?): ElectronicReceiptPreference? {
        val notifyInput = doc.select("input").firstOrNull { input ->
            input.id().equals("emailToggle", true) ||
            input.attr("name").equals("isNotify", true) ||
                input.attr("name").contains("notify", true) ||
                input.id().contains("notify", true)
        }
        val surroundingText = notifyInput?.parent()?.text().orEmpty() + " " + doc.text()
        val looksRelevant = surroundingText.contains("квитанц", true) && surroundingText.contains("e-mail", true)
        if (!looksRelevant && notifyInput == null) return null
        val enabled = notifyInput?.let { input ->
            if (input.attr("type").equals("checkbox", true)) input.hasAttr("checked")
            else when {
                input.attr("value").equals("1", true) -> true
                input.attr("value").equals("0", true) -> false
                else -> null
            }
        }
        val email = doc.selectFirst("input[type=email]")?.attr("value")?.trim()?.takeIf { EMAIL.matches(it) }
            ?: profileEmail
        return ElectronicReceiptPreference(enabled = enabled, email = email)
    }

    private fun parseServiceCenter(doc: Document): ServiceCenter? {
        val direct = doc.selectFirst(".service-info")
        val heading = doc.getAllElements().firstOrNull {
            val value = ParserSupport.clean(it.ownText())
            value.contains("Ваш центр", true) ||
                value.contains("Центр обслуживания", true) ||
                value.contains("Ваше подразделение", true)
        }
        val root = direct ?: heading?.closest("section,article,.card") ?: heading?.parent() ?: return null
        val text = ParserSupport.clean(root.text())
        val name = root.selectFirst(".service-name")?.text()?.let(ParserSupport::clean)?.takeIf { it.isNotBlank() }
            ?: ParserSupport.labelValue(root, listOf("Название"))
            ?: Regex("(?i)([А-ЯЁ][^\\n]{3,}(?:участок|МРУЭГХ)[^\\n]*)").find(text)?.groupValues?.get(1)
        val linkedPhones = root.select("a[href^=tel:], .service-phone").mapNotNull { link ->
            val candidate = link.text().takeIf { it.isNotBlank() }
                ?: link.attr("href").removePrefix("tel:")
            normalizePhone(candidate)
        }
        val phones = linkedPhones.ifEmpty {
            Regex("(?<!\\d)(?:\\+7|8)\\s*\\(?\\d{3,5}\\)?[\\d\\s-]{5,}(?!\\d)")
                .findAll(text).mapNotNull { normalizePhone(it.value) }.toList()
        }.distinct()
        return if (name != null || phones.isNotEmpty()) ServiceCenter(name ?: "Центр обслуживания", phones) else null
    }

    private fun normalizePhone(value: String): String? {
        val cleaned = ParserSupport.clean(value)
        val digits = cleaned.filter(Char::isDigit)
        // A 12-digit sequence is an account number, even when it starts with 8.
        if (digits.length != 11 || (digits.firstOrNull() != '7' && digits.firstOrNull() != '8')) return null
        return cleaned
    }

    private fun parseAppeals(doc: Document): List<Appeal> {
        val table = ParserSupport.tableByHeading(doc, "История обращений")
            ?: doc.select("table").firstOrNull { table ->
                val text = ParserSupport.clean(table.text())
                text.contains("Дата", true) && text.contains("Статус", true) &&
                    (text.contains("обращ", true) || text.contains("Лицевой", true))
            }
            ?: return emptyList()
        val headers = ParserSupport.rows(table).firstOrNull().orEmpty().map { it.lowercase() }
        fun index(vararg names: String): Int = headers.indexOfFirst { h -> names.any { n -> h.contains(n, true) } }
        val dateIndex = index("дата")
        val numberIndex = index("номер", "№")
        val accountIndex = index("лицев")
        val statusIndex = index("статус")
        val topicIndex = index("тема", "текст", "обращ")
        return ParserSupport.rows(table).drop(1).mapNotNull { row ->
            if (row.all { it.isBlank() }) return@mapNotNull null
            Appeal(
                date = row.getOrNull(dateIndex.takeIf { it >= 0 } ?: 0)?.let(ParserSupport::parseDate),
                number = row.getOrNull(numberIndex),
                accountNumber = row.getOrNull(accountIndex)?.let(::extractAccount),
                status = row.getOrNull(statusIndex),
                topic = row.getOrNull(topicIndex),
            )
        }.filter { it.date != null || !it.number.isNullOrBlank() || !it.status.isNullOrBlank() || !it.topic.isNullOrBlank() }
    }

    private fun parseAccounts(doc: Document, currentNumber: String?): List<AccountRef> {
        val cards = doc.select(".dropdown-item[data-account]").mapNotNull { item ->
            val number = item.attr("data-account").takeIf { it.matches(Regex("\\d{12}")) } ?: return@mapNotNull null
            val card = doc.select(".account-card").firstOrNull { candidate ->
                candidate.selectFirst(".account-number")?.text()?.contains(number) == true
            }
            AccountRef(
                selector = number, number = number,
                label = card?.selectFirst(".account-address")?.text()?.trim()?.takeIf { it.isNotBlank() }
                    ?: item.text().trim().takeIf { it.isNotBlank() },
                isCurrent = item.hasClass("active") || number == currentNumber,
                isPrimary = card?.hasClass("primary") == true || item.text().contains("Основной", true),
            )
        }.distinctBy { it.number }
        if (cards.isNotEmpty()) return cards
        val anchors = doc.select("a[href*='account=']")
        return anchors.mapNotNull { a ->
            val href = a.absUrl("href").ifBlank { a.attr("href") }
            val selector = href.toHttpUrlOrNull()?.queryParameter("account")
                ?: Regex("[?&]account=([^&#]+)").find(href)?.groupValues?.get(1)?.let(::decode)
                ?: return@mapNotNull null
            val number = Regex("(?<!\\d)\\d{12}(?!\\d)").find(a.text())?.value
                ?: selector.takeIf { it.matches(Regex("\\d{12}")) }
                ?: return@mapNotNull null
            AccountRef(selector, number, ParserSupport.clean(a.text()).replace(number, "").trim(),
                a.hasClass("active") || number == currentNumber, a.text().contains("Основной", true))
        }.distinctBy { it.selector }
    }

    private data class CommonValues(
        val userId: String?,
        val accountUuid: String?,
        val abonentUuid: String?,
        val accountNumber: String?,
        val primaryAccountNumber: String?,
        val payToken: String?,
    ) {
        fun paymentContext(): PaymentOperationContext? {
            val uid = userId.orEmpty()
            val uuid = accountUuid ?: abonentUuid ?: return null
            val number = accountNumber ?: return null
            val token = payToken.orEmpty()
            return PaymentOperationContext(uid, uuid, number, token)
        }

        fun electronicReceiptContext(email: String?): ElectronicReceiptOperationContext? {
            val uid = userId.orEmpty()
            val token = payToken.orEmpty()
            val abonent = abonentUuid ?: accountUuid ?: return null
            val number = accountNumber ?: return null
            val safeEmail = email?.takeIf { it.isNotBlank() } ?: return null
            return ElectronicReceiptOperationContext(uid, token, abonent, number, safeEmail)
        }
    }

    private fun extractCommonOperationValues(doc: Document, html: String, accountNumber: String?): CommonValues = CommonValues(
        userId = namedValue(doc, html, "UserID") ?: namedValue(doc, html, "userID") ?: namedValue(doc, html, "iduser"),
        accountUuid = scriptObjectValue(html, listOf("currentUserData"), "uuid")
            ?: scriptObjectValue(html, listOf("profileData", "pokazaniaData"), "abonentUuid")
            ?: (if (doc.selectFirst(".dropdown-item[data-account]") != null) namedValue(doc, html, "abonentUuid") else null)
            ?: namedValue(doc, html, "UUID") ?: namedValue(doc, html, "uuid") ?: namedValue(doc, html, "abonentUuid") ?: Regex("(?i)\\b(?:uuid|abonentUuid)\\s*:\\s*[\\\"\u0027]([0-9a-f-]{36})[\\\"\u0027]").find(html)?.groupValues?.getOrNull(1),
        abonentUuid = scriptObjectValue(html, listOf("profileData", "pokazaniaData"), "abonentUuid")
            ?: namedValue(doc, html, "abonentUuid"),
        accountNumber = scriptObjectValue(html, listOf("currentUserData"), "accountNumber")
            ?: namedValue(doc, html, "NUMLK") ?: namedValue(doc, html, "numLK") ?: accountNumber,
        primaryAccountNumber = doc.selectFirst(".account-card.primary .account-number")?.text()?.let { extractAccount(it) }
            ?: namedValue(doc, html, "osnovNum") ?: accountNumber,
        payToken = namedValue(doc, html, "payToken"),
    )

    private fun namedValue(root: Element, fullHtml: String, name: String): String? {
        val cssSafe = name.replace("'", "\\'")
        root.selectFirst("input[name='$cssSafe']")?.attr("value")?.takeIf { it.isNotBlank() }?.let { return it }
        root.selectFirst("*[data-$name]")?.attr("data-$name")?.takeIf { it.isNotBlank() }?.let { return it }
        root.selectFirst("*[data-${name.lowercase()}]")?.attr("data-${name.lowercase()}")?.takeIf { it.isNotBlank() }?.let { return it }
        val patterns = listOf(
            Regex("(?i)[\"']${Regex.escape(name)}[\"']\\s*:\\s*[\"']([^\"']+)[\"']"),
            Regex("(?i)\\b${Regex.escape(name)}\\s*:\\s*[\"']([^\"']+)[\"']"),
            Regex("(?i)\\b${Regex.escape(name)}\\s*=\\s*[\"']([^\"']+)[\"']"),
            Regex("(?i)${Regex.escape(name)}=([^&\"'\\s<>]+)"),
        )
        return patterns.firstNotNullOfOrNull { pattern -> pattern.find(fullHtml)?.groupValues?.getOrNull(1)?.let(::decode) }
    }

    private fun scriptObjectValue(html: String, objectNames: List<String>, property: String): String? =
        objectNames.firstNotNullOfOrNull { objectName ->
            val body = Regex(
                "(?is)\\b(?:const|let|var)\\s+${Regex.escape(objectName)}\\s*=\\s*\\{(.{0,12000}?)\\}\\s*;",
            ).find(html)?.groupValues?.getOrNull(1) ?: return@firstNotNullOfOrNull null
            Regex("(?i)(?:[\"']${Regex.escape(property)}[\"']|\\b${Regex.escape(property)})\\s*:\\s*[\"']([^\"']+)[\"']")
                .find(body)?.groupValues?.getOrNull(1)?.let(::decode)
        }

    private fun findDeleteTarget(doc: Document, accountNumber: String): String? {
        doc.select(".account-card[data-account-id]").firstOrNull { card ->
            card.selectFirst(".account-number")?.text()?.contains(accountNumber) == true
        }?.attr("data-account-id")?.takeIf { it.isNotBlank() }?.let { return it }
        val anchor = doc.select("a").firstOrNull { ParserSupport.clean(it.text()).contains(accountNumber) }
        var root: Element? = anchor
        repeat(5) {
            val candidate = root ?: return@repeat
            candidate.selectFirst("input[name=idLKforDelete]")?.attr("value")?.takeIf { it.isNotBlank() }?.let { return it }
            candidate.selectFirst("*[data-idlkfordelete]")?.attr("data-idlkfordelete")?.takeIf { it.isNotBlank() }?.let { return it }
            val localHtml = candidate.outerHtml()
            val patterns = listOf(
                Regex("(?i)idLKforDelete[^A-Za-z0-9_-]{1,12}[\"']?([A-Za-z0-9_-]{3,})"),
                Regex("(?i)deleteAccount\\s*\\(\\s*[\"']([^\"']+)[\"']"),
            )
            patterns.firstNotNullOfOrNull { it.find(localHtml)?.groupValues?.getOrNull(1) }?.let { return it }
            root = candidate.parent()
        }
        return null
    }

    private fun parseSessid(doc: Document): String? =
        doc.selectFirst("input[name=sessid]")?.attr("value")?.takeIf { it.isNotBlank() }
            ?: doc.select("a[href*='sessid=']").firstNotNullOfOrNull { a ->
                Regex("[?&]sessid=([^&#]+)").find(a.attr("href"))?.groupValues?.get(1)?.let(::decode)
            }

    private fun regexAfter(text: String, label: String): String? =
        Regex("(?i)${Regex.escape(label)}\\s*:\\s*([^|]{2,120}?)(?=\\s+(?:ФИО|Номер ЛС|Общая площадь|Кол-во|Баланс)\\b|$)")
            .find(ParserSupport.clean(text))?.groupValues?.get(1)?.trim()

    private fun extractAccount(text: String): String? = Regex("(?<!\\d)\\d{12}(?!\\d)").find(text)?.value

    private fun findMoneyAfter(text: String, label: String): MoneyAmount? {
        val segment = Regex("(?i)${Regex.escape(label)}.{0,120}?\\s*р\\.?")
            .find(ParserSupport.normalizeSigns(text))?.value ?: return null
        val amount = Regex(
            "([-+]?\\d{1,3}(?:[ \\u00A0]\\d{3})*(?:[.,]\\d{1,2})?|[-+]?\\d+(?:[.,]\\d{1,2})?)\\s*р",
            RegexOption.IGNORE_CASE,
        ).find(segment)?.groupValues?.get(1) ?: return null
        return ParserSupport.parseDouble(amount)?.let(::MoneyAmount)
    }

    private fun decode(value: String): String = runCatching {
        URLDecoder.decode(value, StandardCharsets.UTF_8.toString())
    }.getOrDefault(value)
}
