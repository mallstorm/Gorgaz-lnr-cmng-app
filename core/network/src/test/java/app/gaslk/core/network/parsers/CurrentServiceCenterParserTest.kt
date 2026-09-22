package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrentServiceCenterParserTest {
    @Test fun accountNumbersNeverBecomePhoneNumbers() {
        val html = """
            <div class="dropdown-item active" data-account="899999999901">899999999901</div>
            <div class="dropdown-item" data-account="899999999902">899999999902</div>
            <div class="card payment-history-card">
              <h3>Центр обслуживания</h3>
              <div class="service-info">
                <div class="service-name">Тестовое подразделение</div>
                <a class="service-phone" href="tel:81234567890">8(123)456-78-90</a>
                <a class="service-phone" href="tel:+71234567891">+7(123)456-78-91</a>
              </div>
            </div>
        """.trimIndent()
        val result = ProfilePageParser().parse(
            html,
            "https://luganskgaz.chmng.ru/lk/profile.php?account=899999999901".toHttpUrl(),
        )
        assertEquals(listOf("8(123)456-78-90", "+7(123)456-78-91"), result.dashboard.serviceCenter?.phones)
        assertEquals("Тестовое подразделение", result.dashboard.serviceCenter?.name)
    }
}
