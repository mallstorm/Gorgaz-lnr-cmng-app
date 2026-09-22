package app.gaslk.core.network

import org.jsoup.Jsoup

/** The receipt identifier is account-scoped and must come from the current LK receipt page. */
internal object CurrentReceiptPageParser {
    private val currentUser = Regex(
        """(?s)\bcurrentUserData\s*=\s*\{.{0,250}?\buuid\s*:\s*["']([0-9a-fA-F-]{36})["'].{0,250}?\baccountNumber\s*:\s*["'](\d{12})["']""",
    )

    fun accountUuid(html: String, expectedAccount: String): String {
        require(expectedAccount.matches(Regex("""\d{12}""")))
        val document = Jsoup.parse(html)
        val active = document.selectFirst(".dropdown-item.active[data-account]")
            ?.attr("data-account")
        if (active != expectedAccount) {
            throw BackendCompatibilityException("Receipt page belongs to a different account")
        }
        val data = document.select("script").mapNotNull { script ->
            currentUser.find(script.data()) ?: currentUser.find(script.html())
        }.firstOrNull() ?: throw BackendCompatibilityException("Receipt account identifier is unavailable")
        if (data.groupValues[2] != expectedAccount) {
            throw BackendCompatibilityException("Receipt identity differs from the selected account")
        }
        return data.groupValues[1]
    }
}
