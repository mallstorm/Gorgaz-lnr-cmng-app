package app.gaslk.feature.home

object HomePresentationRules {
    const val ACCOUNT_COPY_DELAY_MS = 1_000L

    fun maskAccount(value: String?): String = value
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.let { if (it.length <= 4) it else "••••••••${it.takeLast(4)}" }
        ?: "ЛС не определён"

    fun accountCopyPayload(value: String?): String? = value
        ?.trim()
        ?.takeIf { it.isNotBlank() }

    fun compactAddress(value: String): String = value
        .replace(Regex("^\\s*\\d{6}\\s*,?\\s*"), "")
        .replace(Regex("(?i)Луганская\\s+Народная\\s+(?:Республика|респ\\.)\\s*,?\\s*"), "")
        .replace(Regex("(?i)Российская\\s+Федерация\\s*,?\\s*"), "")
        .replace(Regex("\\s*,\\s*"), ", ")
        .replace(Regex("\\s+"), " ")
        .trim(' ', ',')
}
