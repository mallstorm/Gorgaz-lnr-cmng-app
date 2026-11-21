package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.GuestBranch
import app.gaslk.core.network.GuestCaptcha
import app.gaslk.core.network.GuestManagement
import app.gaslk.core.network.GuestReadingsEndpointPolicy
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup

/** Parses the live https://www.chmng.ru/pokazania/ page (combobox `ul > li`, not `<select>`). */
class GuestReadingsPageParser {
    data class ParsedPage(
        val branches: List<GuestBranch>,
        val managements: List<GuestManagement>,
        val captcha: GuestCaptcha,
    )

    fun parse(html: String, pageUrl: HttpUrl): ParsedPage {
        if (html.isBlank()) throw BackendCompatibilityException("Guest readings page is empty")
        val document = Jsoup.parse(html, pageUrl.toString())
        val form = document.selectFirst(".send-meters__content__form form")
            ?: document.select("form").firstOrNull { it.selectFirst("input[name=captcha_code]") != null }
            ?: throw BackendCompatibilityException("Guest readings form is missing")

        val branchField = form.selectFirst("input[name=branch]")?.parent()
            ?: throw BackendCompatibilityException("Guest branch field is missing")
        val branches = branchField.select("li[data-id]").mapNotNull { li ->
            val id = li.attr("data-id").trim()
            val label = li.attr("data-value").ifBlank { li.text() }.trim()
            if (id.isEmpty() || label.isEmpty()) null else GuestBranch(id, label, baseFor(label, id))
        }.distinctBy { it.id }
        if (branches.isEmpty()) throw BackendCompatibilityException("Guest branch list is empty")

        val managements = form.selectFirst("input[name=uch]")?.parent()
            ?.select("li[data-value]")
            ?.mapNotNull { li ->
                val label = li.attr("data-value").ifBlank { li.text() }.trim()
                if (label.isEmpty()) return@mapNotNull null
                val prefix = PREFIX.find(li.attr("onclick"))?.groupValues?.get(1)
                GuestManagement(label, prefix)
            }
            ?.distinctBy { it.label }
            .orEmpty()

        val code = form.selectFirst("input[name=captcha_code]")?.attr("value")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw BackendCompatibilityException("Guest CAPTCHA code is missing")
        val image = form.selectFirst("img[src*=captcha]")?.absUrl("src")?.toHttpUrlOrNull()
            ?: pageUrl.resolve("/bitrix/tools/captcha.php?captcha_code=$code")
            ?: throw BackendCompatibilityException("Guest CAPTCHA image is missing")
        if (!GuestReadingsEndpointPolicy.isAllowed(image)) {
            throw BackendCompatibilityException("Guest CAPTCHA image is outside the allowlist")
        }
        return ParsedPage(branches, managements, GuestCaptcha(code, image))
    }

    companion object {
        private val PREFIX = Regex("changePlaceholder\\(\\s*['\"](\\d+)")

        /** Mirrors `branchMap` in send-form.js, including its `zapozhgaz` spelling. */
        fun baseFor(label: String, id: String): String = when {
            label.contains("Луганскгаз") -> "luganskgaz"
            label.contains("Херсонгаз") -> "hersongaz"
            label.contains("Запорожгаз") -> "zapozhgaz"
            label.contains("Донбассгаз") -> "donbassgaz"
            else -> id
        }
    }
}
