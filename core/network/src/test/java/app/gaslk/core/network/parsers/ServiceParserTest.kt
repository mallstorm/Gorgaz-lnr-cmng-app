package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class ServiceParserTest {
    @Test fun parsesServiceCenterAndAppealWithoutRealPersonalData() {
        val html = requireNotNull(javaClass.classLoader?.getResource("service_fixture.html")).readText()
        val parsed = ProfilePageParser().parse(html, "https://luganskgaz.chmng.ru/lk/profile.php?open=centr".toHttpUrl())
        assertEquals("Тестовый участок", parsed.dashboard.serviceCenter?.name)
        assertEquals(1, parsed.dashboard.appeals.size)
        assertEquals("Закрыто", parsed.dashboard.appeals.single().status)
    }

    @Test fun accountNumberIsNeverParsedAsServicePhone() {
        val html = """
            <div class="dropdown-item active" data-account="812345678901">ЛС 812345678901</div>
            <div class="card">
              <h3>Центр обслуживания</h3>
              <div class="service-info">
                <div class="service-name">Тестовое МРУЭГХ, тестовый участок</div>
                <a class="service-phone" href="tel:88573572809">8 (85735) 7-28-09</a>
                <a class="service-phone" href="tel:+79591202260">+7 959 120-22-60</a>
              </div>
            </div>
        """.trimIndent()

        val parsed = ProfilePageParser().parse(
            html,
            "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl(),
        )

        assertEquals(2, parsed.dashboard.serviceCenter?.phones?.size)
        assertFalse(parsed.dashboard.serviceCenter?.phones.orEmpty().any { it.filter(Char::isDigit).length == 12 })
    }
}
