package app.gaslk.core.network

import org.jsoup.Jsoup

enum class AccountFormAck { SUCCESS, REJECTED, UNKNOWN }

data class AccountFormResponseSummary(
    val ack: AccountFormAck,
    val message: String? = null,
)

/** Conservative classifier for server-rendered account-management form replies. */
object AccountFormResponseClassifier {
    fun classify(html: String): AccountFormResponseSummary {
        val document = Jsoup.parse(html)
        val text = document.text().replace(Regex("\\s+"), " ").trim()
        val lower = text.lowercase()

        val explicitError = document.selectFirst(
            ".alert-danger, .alert-error, .error-message, [data-error], [class*=\"form-error\"]",
        )?.text()?.trim()?.takeIf { it.isNotBlank() }
        if (explicitError != null) return AccountFormResponseSummary(AccountFormAck.REJECTED, explicitError)

        val rejected = when {
            Regex("(?i)(^|[.!?]\\s*)ошиб(?:ка|ки)[:\\s]").containsMatchIn(text) -> "Сервис сообщил об ошибке"
            "лицевой счёт не найден" in lower || "лицевой счет не найден" in lower -> "Лицевой счёт не найден"
            "данные не совпадают" in lower -> "Данные подтверждения не совпали"
            else -> null
        }
        if (rejected != null) return AccountFormResponseSummary(AccountFormAck.REJECTED, rejected)

        val explicitSuccess = document.selectFirst(".alert-success, .success-message, [data-success]")
            ?.text()?.trim()?.takeIf { it.isNotBlank() }
        if (explicitSuccess != null) return AccountFormResponseSummary(AccountFormAck.SUCCESS, explicitSuccess)

        val successPhrase = listOf(
            "успешно добавлен",
            "успешно удален",
            "успешно удалён",
            "лицевой счёт добавлен",
            "лицевой счет добавлен",
            "лицевой счёт удален",
            "лицевой счёт удалён",
            "лицевой счет удален",
        ).firstOrNull { it in lower }
        if (successPhrase != null) return AccountFormResponseSummary(AccountFormAck.SUCCESS)

        return AccountFormResponseSummary(AccountFormAck.UNKNOWN)
    }
}
