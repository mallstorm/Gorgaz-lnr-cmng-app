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
}
