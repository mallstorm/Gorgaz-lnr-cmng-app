package app.gaslk.feature.auth

internal object GuestReadingsValidation {
    fun account(value: String): String? = when {
        value.filter(Char::isDigit).length != 12 -> "Введите 12-значный номер лицевого счёта"
        else -> null
    }

    fun reading(value: String): String? {
        val normalized = value.trim().replace(',', '.')
        return when {
            normalized.isBlank() -> "Введите текущее показание"
            !normalized.matches(Regex("\\d{1,12}(?:\\.\\d{1,3})?")) -> "Проверьте формат показания"
            else -> null
        }
    }

    fun captcha(value: String): String? =
        if (value.trim().isBlank()) "Введите код с картинки" else null
}
