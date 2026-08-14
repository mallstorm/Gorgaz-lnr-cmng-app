package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import okhttp3.HttpUrl
import org.jsoup.Jsoup

data class CaptchaDescriptor(
    val code: String,
    val imageUrl: String,
)

class PublicAuthPageParser {
    fun parseCaptcha(html: String, pageUrl: HttpUrl): CaptchaDescriptor {
        val doc = Jsoup.parse(html, pageUrl.toString())
        val code = doc.selectFirst("input[name=captcha_code]")?.attr("value")?.takeIf { it.isNotBlank() }
            ?: Regex("(?i)captcha_code[=:'\\\"\\s]+([A-Za-z0-9_-]{8,})").find(html)?.groupValues?.getOrNull(1)
            ?: throw BackendCompatibilityException("Registration CAPTCHA id was not found")
        val imageUrl = doc.select("img").firstOrNull { img ->
            val src = img.attr("src")
            src.contains("captcha", true) || src.contains(code, true)
        }?.absUrl("src")?.takeIf { it.isNotBlank() }
            ?: pageUrl.resolve("/bitrix/tools/captcha.php?captcha_code=$code")?.toString()
            ?: throw BackendCompatibilityException("Registration CAPTCHA URL was not found")
        return CaptchaDescriptor(code, imageUrl)
    }

    fun registrationError(html: String): String? {
        val text = Jsoup.parse(html).text()
        val lower = text.lowercase()
        return when {
            "captcha" in lower && ("невер" in lower || "ошиб" in lower) -> "Неверно введён код с картинки"
            "парол" in lower && ("совпад" in lower || "различ" in lower) -> "Пароли не совпадают"
            "уже зарегистр" in lower || "уже существует" in lower -> "Такой e-mail уже зарегистрирован"
            "ошибка" in lower -> Regex("(?i)ошибка[:\\s]+(.{3,180})").find(text)?.groupValues?.getOrNull(1)?.trim()
                ?: "Сервис отклонил регистрацию"
            else -> null
        }
    }
}
