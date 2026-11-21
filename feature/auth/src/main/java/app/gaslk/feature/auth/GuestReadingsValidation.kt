package app.gaslk.feature.auth

import app.gaslk.core.network.GuestBranch
import app.gaslk.core.network.GuestManagement

internal object GuestReadingsValidation {
    /** 12 digits for Luganskgaz (the site enforces minlength/maxlength 12); other branches: any number. */
    fun account(value: String, branch: GuestBranch? = null): String? {
        val digits = value.filter(Char::isDigit)
        val required = branch?.accountLength ?: if (branch == null) 12 else null
        return when {
            digits.isEmpty() -> "Введите номер лицевого счёта"
            required != null && digits.length != required -> "Номер лицевого счёта должен содержать $required цифр"
            else -> null
        }
    }

    /** Soft check: the site shows the expected prefix of each management as a placeholder. */
    fun prefixWarning(value: String, management: GuestManagement?): String? {
        val prefix = management?.accountPrefix ?: return null
        val digits = value.filter(Char::isDigit)
        if (digits.isEmpty()) return null
        val comparable = minOf(prefix.length, digits.length)
        return if (digits.take(comparable) != prefix.take(comparable)) {
            "Для выбранного участка номер обычно начинается с $prefix"
        } else null
    }

    fun reading(value: String): String? {
        val normalized = value.trim().replace(',', '.')
        return when {
            normalized.isBlank() -> "Введите текущее показание"
            !normalized.matches(Regex("\\d{1,9}(?:\\.\\d{1,3})?")) -> "Проверьте формат показания"
            else -> null
        }
    }

    fun captcha(value: String): String? =
        if (value.trim().isBlank()) "Введите код с картинки" else null

    fun sanitizeReading(raw: String): String {
        val out = StringBuilder()
        var separator = false
        var fraction = 0
        raw.forEach { ch ->
            when {
                ch.isDigit() && !separator && out.length < 9 -> out.append(ch)
                ch.isDigit() && separator && fraction < 3 -> { out.append(ch); fraction++ }
                (ch == ',' || ch == '.') && !separator && out.isNotEmpty() -> { out.append(','); separator = true }
            }
        }
        return out.toString()
    }
}
