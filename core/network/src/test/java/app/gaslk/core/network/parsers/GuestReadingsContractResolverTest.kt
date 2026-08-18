package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class GuestReadingsContractResolverTest {
    private val pageUrl = "https://www.chmng.ru/pokazania/".toHttpUrl()
    private val resolver = GuestReadingsContractResolver()

    @Test
    fun resolvesAjaxControlsAddressedByIdInsteadOfName() {
        val html = """
            <!doctype html><html><body>
              <select id="filial">
                <option value="">Выберите филиал</option>
                <option value="" data-base="lnr">«Луганскгаз» филиал ООО «ЧМНГ»</option>
                <option value="" data-base="dnr">«Донбассгаз» филиал ООО «ЧМНГ»</option>
              </select>
              <select id="management">
                <option value="">Выберите управление</option>
                <option value="" data-value="krasnodon" data-base="lnr">Краснодонское управление (Краснодон)</option>
              </select>
              <input id="account-number" maxlength="12" placeholder="Номер лицевого счета" />
              <input id="meter-new" placeholder="Текущие показания счетчика" />
              <select id="equipmUuid"><option value="">Выберите счётчик</option></select>
              <img src="/bitrix/tools/captcha.php?captcha_code=ajax-token-42" alt="CAPTCHA" />
              <input id="captcha_word" placeholder="Введите код" />
              <label><input type="checkbox" id="consent" value="Y" /> Даю согласие на обработку персональных данных</label>
            </body></html>
        """.trimIndent()

        val page = resolver.parse(html, pageUrl)

        assertEquals("filial", page.fields.branch)
        assertEquals("management", page.fields.management)
        assertEquals("account-number", page.fields.account)
        assertEquals("meter-new", page.fields.reading)
        assertEquals("equipmUuid", page.fields.meter)
        assertEquals("captcha_word", page.fields.captchaWord)
        assertEquals("consent", page.fields.consent)
        assertEquals("ajax-token-42", page.captcha.code)
        assertEquals("lnr", page.branches.first().base)
        assertEquals("krasnodon", page.managements.single().value)
        assertEquals(12, page.accountMaxLength)
    }
}
