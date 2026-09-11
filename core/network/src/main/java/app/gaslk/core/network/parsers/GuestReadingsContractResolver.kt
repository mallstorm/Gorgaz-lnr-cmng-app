package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.GuestBranchOption
import app.gaslk.core.network.GuestCaptchaDescriptor
import app.gaslk.core.network.GuestManagementOption
import app.gaslk.core.network.GuestReadingsEndpointPolicy
import app.gaslk.core.network.GuestReadingsFieldNames
import okhttp3.HttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Resolves the public readings bootstrap without weakening the mutation safety boundary.
 *
 * The official page is AJAX-driven and has appeared both with classic form `name` attributes
 * and with controls addressed by `id`/data attributes. The strict parser remains the first
 * choice. This resolver is a compatibility fallback for the same visible CHMNG contract when
 * harmless markup details change (form wrapper, name-vs-id, captcha token location, option data).
 */
class GuestReadingsContractResolver(
    private val strictParser: GuestReadingsPageParser = GuestReadingsPageParser(),
) {
    fun parse(html: String, pageUrl: HttpUrl): GuestReadingsPageParser.ParsedPage {
        return try {
            strictParser.parse(html, pageUrl)
        } catch (strictFailure: BackendCompatibilityException) {
            runCatching { parseRecoveredAjaxContract(html, pageUrl) }
                .getOrElse { fallbackFailure ->
                    if (fallbackFailure is BackendCompatibilityException) throw fallbackFailure
                    throw BackendCompatibilityException(
                        "Guest readings AJAX contract is not recognized: ${strictFailure.message}",
                    )
                }
        }
    }

    private fun parseRecoveredAjaxContract(
        html: String,
        pageUrl: HttpUrl,
    ): GuestReadingsPageParser.ParsedPage {
        if (html.isBlank()) throw BackendCompatibilityException("Guest readings page is empty")
        val document = Jsoup.parse(html, pageUrl.toString())
        val selects = document.select("select")
        val visibleInputs = document.select(
            "input:not([type=hidden]):not([type=checkbox]):not([type=radio]):not([type=submit]):not([type=button])",
        )

        val branchSelect = selects.firstOrNull { select ->
            select.select("option").any { it.text().contains("Луганскгаз", ignoreCase = true) }
        } ?: selects.firstOrNull { element ->
            semantic(element).contains("филиал") || key(element).containsAny("branch", "filial", "филиал")
        } ?: throw BackendCompatibilityException("Guest branch selector is missing")

        val managementSelect = selects.firstOrNull { select ->
            select != branchSelect && select.select("option").any { option ->
                option.text().contains("управлен", ignoreCase = true) ||
                    option.text().contains("участ", ignoreCase = true)
            }
        } ?: selects.firstOrNull { element ->
            element != branchSelect && (
                semantic(element).contains("управлен") ||
                    semantic(element).contains("участ") ||
                    key(element).containsAny("management", "section", "uchast", "area")
                )
        } ?: throw BackendCompatibilityException("Guest management selector is missing")

        val accountInput = visibleInputs.firstOrNull { semantic(it).contains("лицев") }
            ?: visibleInputs.firstOrNull { key(it).containsAny("account", "numlk", "num-lk", "licev", "ls") }
            ?: throw BackendCompatibilityException("Guest account field is missing")

        val readingInput = visibleInputs.firstOrNull { element ->
            element != accountInput && semantic(element).contains("показан") &&
                !semantic(element).contains("предыдущ")
        } ?: visibleInputs.firstOrNull { element ->
            element != accountInput && key(element).containsAny("meter-new", "meternew", "reading", "pokaz")
        } ?: throw BackendCompatibilityException("Guest reading field is missing")

        val meterSelect = selects.firstOrNull { select ->
            select != branchSelect && select != managementSelect &&
                select.select("option").any { option ->
                    option.text().contains("счётчик", ignoreCase = true) ||
                        option.text().contains("счетчик", ignoreCase = true)
                }
        } ?: selects.firstOrNull { select ->
            select != branchSelect && select != managementSelect &&
                key(select).containsAny("equip", "meter", "counter")
        } ?: throw BackendCompatibilityException("Guest meter selector is missing")

        val captchaWordInput = visibleInputs.firstOrNull { element ->
            element != accountInput && element != readingInput && (
                semantic(element).contains("введите код") ||
                    semantic(element).contains("captcha") ||
                    semantic(element).contains("капч") ||
                    key(element).containsAny("captcha_word", "captcha-word", "captchaword", "capcha_word")
                )
        } ?: throw BackendCompatibilityException("Guest CAPTCHA input is missing")

        val captchaImage = document.select("img[src], img[data-src]").firstOrNull { image ->
            val source = image.attr("src").ifBlank { image.attr("data-src") }
            source.contains("captcha", ignoreCase = true) || semantic(image).contains("captcha")
        } ?: throw BackendCompatibilityException("Guest CAPTCHA image is missing")
        val rawImageUrl = captchaImage.attr("src").ifBlank { captchaImage.attr("data-src") }
        val imageUrl = pageUrl.resolve(rawImageUrl)
            ?: throw BackendCompatibilityException("Guest CAPTCHA image URL is invalid")
        GuestReadingsEndpointPolicy.requireAllowed(imageUrl)

        val captchaCodeInput = document.select("input").firstOrNull { element ->
            key(element).containsAny("captcha_code", "captcha-code", "captcha_sid", "captcha-sid", "capcha_code") &&
                element.attr("value").isNotBlank()
        }
        val captchaCode = captchaCodeInput?.attr("value")?.trim().orEmpty().ifBlank {
            imageUrl.queryParameter("captcha_code")?.trim().orEmpty()
        }.ifBlank {
            imageUrl.queryParameter("captcha_sid")?.trim().orEmpty()
        }.ifBlank {
            throw BackendCompatibilityException("Guest CAPTCHA token is missing")
        }

        val checkboxes = document.select("input[type=checkbox]")
        val consentInput = checkboxes.firstOrNull { element ->
            semantic(element).contains("соглас") || key(element).containsAny("consent", "agree", "agreement")
        } ?: checkboxes.singleOrNull()
            ?: throw BackendCompatibilityException("Guest consent field is missing")

        val branches = branchSelect.select("option").mapNotNull(::branchOption).distinctBy { it.value }
        val managements = managementSelect.select("option").mapNotNull(::managementOption).distinctBy { it.value }
        if (branches.isEmpty() || managements.isEmpty()) {
            throw BackendCompatibilityException("Guest readings selectors have no options")
        }

        val baseInput = document.selectFirst("input[name=base], input#base")
        val fields = GuestReadingsFieldNames(
            branch = requestKey(branchSelect, "branch"),
            management = requestKey(managementSelect, "management"),
            account = requestKey(accountInput, "account-number"),
            reading = requestKey(readingInput, "meter-new"),
            meter = requestKey(meterSelect, "equipmUuid"),
            captchaCode = captchaCodeInput?.let { requestKey(it, "captcha_code") } ?: "captcha_code",
            captchaWord = requestKey(captchaWordInput, "captcha_word"),
            consent = requestKey(consentInput, "consent"),
            consentValue = consentInput.attr("value").ifBlank { "Y" },
            base = baseInput?.let { requestKey(it, "base") } ?: "base",
        )

        val accountMaxLength = accountInput.attr("maxlength").toIntOrNull()?.coerceIn(12, 32) ?: 12
        return GuestReadingsPageParser.ParsedPage(
            branches = branches,
            managements = managements,
            fields = fields,
            captcha = GuestCaptchaDescriptor(captchaCode, imageUrl),
            accountMaxLength = accountMaxLength,
        )
    }

    private fun branchOption(option: Element): GuestBranchOption? {
        val label = option.text().trim()
        if (label.isBlank() || looksPlaceholder(label)) return null
        val dataValue = firstNonBlank(option, "data-value", "data-branch", "data-filial", "data-code", "data-base")
        val value = option.attr("value").trim().ifBlank { dataValue }.ifBlank { label }
        val base = firstNonBlank(option, "data-base", "data-code", "data-branch", "data-filial")
            .ifBlank { value }
        return GuestBranchOption(value = value, label = label, base = base)
    }

    private fun managementOption(option: Element): GuestManagementOption? {
        val label = option.text().trim()
        if (label.isBlank() || looksPlaceholder(label)) return null
        val dataValue = firstNonBlank(option, "data-value", "data-section", "data-management", "data-code")
        val value = option.attr("value").trim().ifBlank { dataValue }.ifBlank { label }
        val scope = firstNonBlank(option, "data-base", "data-branch", "data-filial", "data-section")
            .ifBlank { null }
        return GuestManagementOption(value = value, label = label, branchScope = scope)
    }

    private fun requestKey(element: Element, fallback: String): String =
        element.attr("name").trim()
            .ifBlank { element.id().trim() }
            .ifBlank { element.attr("data-name").trim() }
            .ifBlank { fallback }

    private fun key(element: Element): String = buildString {
        append(element.attr("name")).append(' ')
        append(element.id()).append(' ')
        append(element.attr("data-name")).append(' ')
        append(element.attr("class"))
    }.lowercase()

    private fun semantic(element: Element): String = buildString {
        append(key(element)).append(' ')
        append(element.attr("placeholder")).append(' ')
        append(element.attr("aria-label")).append(' ')
        append(element.attr("title")).append(' ')
        append(element.attr("alt")).append(' ')
        append(element.previousElementSibling()?.text().orEmpty()).append(' ')
        append(element.parent()?.ownText().orEmpty()).append(' ')
        append(element.closest("label")?.text().orEmpty()).append(' ')
        val id = element.id()
        if (id.isNotBlank()) {
            append(element.ownerDocument()?.getElementsByAttributeValue("for", id)?.firstOrNull()?.text().orEmpty())
        }
    }.lowercase()

    private fun firstNonBlank(element: Element, vararg attributes: String): String =
        attributes.asSequence().map { element.attr(it).trim() }.firstOrNull { it.isNotBlank() }.orEmpty()

    private fun looksPlaceholder(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower.startsWith("выберите") || lower == "-" || lower == "—"
    }

    private fun String.containsAny(vararg needles: String): Boolean = needles.any { contains(it, ignoreCase = true) }
}
