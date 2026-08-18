package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.GuestBranchOption
import app.gaslk.core.network.GuestCaptchaDescriptor
import app.gaslk.core.network.GuestManagementOption
import app.gaslk.core.network.GuestReadingsEndpointPolicy
import app.gaslk.core.network.GuestReadingsFieldNames
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

class GuestReadingsPageParser {
    data class ParsedPage(
        val branches: List<GuestBranchOption>,
        val managements: List<GuestManagementOption>,
        val fields: GuestReadingsFieldNames,
        val captcha: GuestCaptchaDescriptor,
        val accountMaxLength: Int,
    )

    fun parse(html: String, pageUrl: HttpUrl): ParsedPage {
        if (html.isBlank()) throw BackendCompatibilityException("Guest readings page is empty")
        val document = Jsoup.parse(html, pageUrl.toString())
        val form = document.select("form").firstOrNull { candidate ->
            candidate.select("input:not([type=hidden])").any { input -> semantic(input).contains("лицев") }
        } ?: document.selectFirst("form")
            ?: throw BackendCompatibilityException("Guest readings form is missing")

        val selects = form.select("select")
        val visibleInputs = form.select("input:not([type=hidden])")
        val branchSelect = selects.firstOrNull { select ->
            val text = semantic(select)
            text.contains("филиал") || select.select("option").any { it.text().contains("Луганскгаз", true) }
        } ?: throw BackendCompatibilityException("Guest branch selector is missing")

        val managementSelect = selects.firstOrNull { select ->
            if (select == branchSelect) return@firstOrNull false
            val text = semantic(select)
            text.contains("управлен") || text.contains("участ") ||
                select.select("option").any { option -> option.text().contains("управлен", true) }
        } ?: throw BackendCompatibilityException("Guest management selector is missing")

        val accountInput = visibleInputs.firstOrNull { semantic(it).contains("лицев") }
            ?: throw BackendCompatibilityException("Guest account field is missing")
        val readingInput = visibleInputs.firstOrNull { element ->
            val text = semantic(element)
            text.contains("показан") && !text.contains("предыдущ")
        } ?: throw BackendCompatibilityException("Guest reading field is missing")

        val meterSelect = selects.firstOrNull { select ->
            select != branchSelect && select != managementSelect && semantic(select).contains("сч")
        } ?: selects.firstOrNull { select ->
            select != branchSelect && select != managementSelect &&
                select.attr("name").contains("equip", true)
        } ?: throw BackendCompatibilityException("Guest meter selector is missing")

        val captchaWordInput = visibleInputs.firstOrNull { element ->
            val text = semantic(element)
            text.contains("captcha") || text.contains("капч") || text.contains("код с карт") || text.contains("код")
        } ?: throw BackendCompatibilityException("Guest CAPTCHA input is missing")

        val captchaCodeInput = form.select("input[type=hidden]").firstOrNull { element ->
            val name = element.attr("name").lowercase()
            (name.contains("captcha") || name.contains("capcha")) && element.attr("value").isNotBlank()
        } ?: form.selectFirst("input[name=captcha_code]")
            ?: throw BackendCompatibilityException("Guest CAPTCHA token is missing")

        val captchaImage = findCaptchaImage(form, captchaWordInput)
            ?: throw BackendCompatibilityException("Guest CAPTCHA image is missing")
        val imageUrl = runCatching { captchaImage.absUrl("src").toHttpUrl() }.getOrNull()
            ?: throw BackendCompatibilityException("Guest CAPTCHA image URL is invalid")
        GuestReadingsEndpointPolicy.requireAllowed(imageUrl)

        val consentInput = form.select("input[type=checkbox]").firstOrNull { element ->
            semantic(element).contains("соглас") || element.attr("name").contains("consent", true)
        } ?: throw BackendCompatibilityException("Guest consent field is missing")

        val branches = parseBranches(branchSelect)
        val managements = parseManagements(managementSelect)
        if (branches.isEmpty() || managements.isEmpty()) {
            throw BackendCompatibilityException("Guest readings selectors have no options")
        }

        val fields = GuestReadingsFieldNames(
            branch = requireName(branchSelect, "branch"),
            management = requireName(managementSelect, "management"),
            account = requireName(accountInput, "account"),
            reading = requireName(readingInput, "reading"),
            meter = requireName(meterSelect, "meter"),
            captchaCode = requireName(captchaCodeInput, "captcha code"),
            captchaWord = requireName(captchaWordInput, "captcha word"),
            consent = requireName(consentInput, "consent"),
            consentValue = consentInput.attr("value").ifBlank { "Y" },
            base = form.selectFirst("input[name=base]")?.attr("name")?.ifBlank { null } ?: "base",
        )
        val accountMaxLength = accountInput.attr("maxlength").toIntOrNull()?.coerceIn(12, 32) ?: 12

        return ParsedPage(
            branches = branches,
            managements = managements,
            fields = fields,
            captcha = GuestCaptchaDescriptor(
                code = captchaCodeInput.attr("value").trim().ifBlank {
                    throw BackendCompatibilityException("Guest CAPTCHA token is empty")
                },
                imageUrl = imageUrl,
            ),
            accountMaxLength = accountMaxLength,
        )
    }

    private fun parseBranches(select: Element): List<GuestBranchOption> =
        select.select("option").mapNotNull { option ->
            val value = option.attr("value").trim()
            val label = option.text().trim()
            if (value.isBlank() || label.isBlank() || looksPlaceholder(label)) return@mapNotNull null
            val base = sequenceOf("data-base", "data-code", "data-branch", "data-filial")
                .map { option.attr(it).trim() }
                .firstOrNull { it.isNotBlank() }
                ?: value
            GuestBranchOption(value = value, label = label, base = base)
        }.distinctBy { it.value }

    private fun parseManagements(select: Element): List<GuestManagementOption> =
        select.select("option").mapNotNull { option ->
            val value = option.attr("value").trim()
            val label = option.text().trim()
            if (value.isBlank() || label.isBlank() || looksPlaceholder(label)) return@mapNotNull null
            val scope = sequenceOf("data-base", "data-branch", "data-filial", "data-section")
                .map { option.attr(it).trim() }
                .firstOrNull { it.isNotBlank() }
            GuestManagementOption(value = value, label = label, branchScope = scope)
        }.distinctBy { it.value }

    private fun findCaptchaImage(form: Element, input: Element): Element? {
        val local = input.parent()?.select("img[src]")?.firstOrNull { image ->
            image.attr("src").contains("captcha", true) || semantic(image).contains("captcha")
        }
        if (local != null) return local
        return form.select("img[src]").firstOrNull { image ->
            val text = semantic(image)
            image.attr("src").contains("captcha", true) || text.contains("captcha") || text.contains("код")
        }
    }

    private fun semantic(element: Element): String = buildString {
        append(element.attr("name")).append(' ')
        append(element.attr("id")).append(' ')
        append(element.attr("placeholder")).append(' ')
        append(element.attr("aria-label")).append(' ')
        append(element.attr("title")).append(' ')
        append(element.attr("alt")).append(' ')
        append(element.previousElementSibling()?.text().orEmpty()).append(' ')
        append(element.parent()?.ownText().orEmpty())
    }.lowercase()

    private fun requireName(element: Element, label: String): String =
        element.attr("name").trim().ifBlank {
            throw BackendCompatibilityException("Guest $label field has no name")
        }

    private fun looksPlaceholder(text: String): Boolean {
        val lower = text.lowercase()
        return lower.startsWith("выберите") || lower == "-" || lower == "—"
    }
}
