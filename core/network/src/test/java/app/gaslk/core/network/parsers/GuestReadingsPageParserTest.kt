package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestReadingsPageParserTest {
    private val parser = GuestReadingsPageParser()
    private val pageUrl = "https://www.chmng.ru/pokazania/".toHttpUrl()

    @Test
    fun parsesSanitizedOfficialContract() {
        val html = fixture()
        val page = parser.parse(html, pageUrl)

        assertEquals(2, page.branches.size)
        assertEquals("Луганскгаз", page.branches.first().label)
        assertEquals("lnr", page.branches.first().base)
        assertEquals("account-number", page.fields.account)
        assertEquals("meter-new", page.fields.reading)
        assertEquals("equipmUuid", page.fields.meter)
        assertEquals("captcha_code", page.fields.captchaCode)
        assertEquals("captcha_word", page.fields.captchaWord)
        assertEquals("consent", page.fields.consent)
        assertEquals("fixture-code", page.captcha.code)
        assertEquals("https://www.chmng.ru/pokazania/captcha/fixture.jpg", page.captcha.imageUrl.toString())
        assertEquals(12, page.accountMaxLength)
        assertEquals(3, page.managements.size)
    }

    @Test
    fun parsesAjaxPageWithoutFormAndReadsCaptchaCodeFromOfficialImageUrl() {
        val html = fixture()
            .replace("<form action=\"/pokazania/response.php\">", "<main id=\"guest-readings\">")
            .replace("</form>", "</main>")
            .replace("<input type=\"hidden\" name=\"captcha_code\" value=\"fixture-code\" />", "")
            .replace(
                "/pokazania/captcha/fixture.jpg",
                "/bitrix/tools/captcha.php?captcha_code=url-token-123",
            )

        val page = parser.parse(html, pageUrl)

        assertEquals("captcha_code", page.fields.captchaCode)
        assertEquals("url-token-123", page.captcha.code)
        assertEquals(
            "https://www.chmng.ru/bitrix/tools/captcha.php?captcha_code=url-token-123",
            page.captcha.imageUrl.toString(),
        )
    }

    @Test(expected = BackendCompatibilityException::class)
    fun failsClosedWhenCaptchaTokenDisappearsFromFieldAndImage() {
        val html = fixture()
            .replace("name=\"captcha_code\" value=\"fixture-code\"", "name=\"removed_token\" value=\"fixture-code\"")
        parser.parse(html, pageUrl)
    }

    @Test(expected = BackendCompatibilityException::class)
    fun rejectsCaptchaOutsideAllowlist() {
        val html = fixture()
            .replace("/pokazania/captcha/fixture.jpg", "https://example.com/captcha.jpg")
        parser.parse(html, pageUrl)
    }

    @Test
    fun bootstrapCanScopeManagementsByBranch() {
        val page = parser.parse(fixture(), pageUrl)
        val lugansk = page.branches.first()
        val scoped = page.managements.filter { it.branchScope == lugansk.base }
        assertEquals(2, scoped.size)
        assertTrue(scoped.all { it.label.contains("управление", true) })
    }

    private fun fixture(): String =
        checkNotNull(javaClass.classLoader?.getResource("guest_readings_form.html")).readText()
}
