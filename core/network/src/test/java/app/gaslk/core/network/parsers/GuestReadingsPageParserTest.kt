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
        val html = checkNotNull(javaClass.classLoader?.getResource("guest_readings_form.html")).readText()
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

    @Test(expected = BackendCompatibilityException::class)
    fun failsClosedWhenCaptchaTokenDisappears() {
        val html = checkNotNull(javaClass.classLoader?.getResource("guest_readings_form.html")).readText()
            .replace("name=\"captcha_code\" value=\"fixture-code\"", "name=\"removed_token\" value=\"fixture-code\"")
        parser.parse(html, pageUrl)
    }

    @Test(expected = BackendCompatibilityException::class)
    fun rejectsCaptchaOutsideAllowlist() {
        val html = checkNotNull(javaClass.classLoader?.getResource("guest_readings_form.html")).readText()
            .replace("/pokazania/captcha/fixture.jpg", "https://example.com/captcha.jpg")
        parser.parse(html, pageUrl)
    }

    @Test
    fun bootstrapCanScopeManagementsByBranch() {
        val html = checkNotNull(javaClass.classLoader?.getResource("guest_readings_form.html")).readText()
        val page = parser.parse(html, pageUrl)
        val lugansk = page.branches.first()
        val scoped = page.managements.filter { it.branchScope == lugansk.base }
        assertEquals(2, scoped.size)
        assertTrue(scoped.all { it.label.contains("управление", true) })
    }
}
