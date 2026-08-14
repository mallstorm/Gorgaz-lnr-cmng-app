package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class PublicAuthPageParserTest {
    @Test fun parsesSanitizedCaptchaDescriptor() {
        val html = requireNotNull(javaClass.classLoader?.getResource("public_auth_fixture.html")).readText()
        val result = PublicAuthPageParser().parseCaptcha(html, "https://luganskgaz.chmng.ru/lk/".toHttpUrl())
        assertEquals("SANITIZED_CAPTCHA_12345678", result.code)
        assertTrue(result.imageUrl.contains("captcha.php"))
        assertTrue(result.imageUrl.startsWith("https://luganskgaz.chmng.ru/"))
    }

    @Test fun mapsRegistrationCaptchaError() {
        val error = PublicAuthPageParser().registrationError("<html><body>Ошибка CAPTCHA: неверный код</body></html>")
        assertEquals("Неверно введён код с картинки", error)
    }
}
