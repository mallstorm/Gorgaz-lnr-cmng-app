package app.gaslk.core.network.parsers

import app.gaslk.core.model.BalanceKind
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParserRegressionBeta59Test {
    private val url = "https://luganskgaz.chmng.ru/lk/profile.php?account=123456789012".toHttpUrl()

    @Test fun typographicMinusInLedgerIsDebt() {
        val html = """
            <html><body><div class="dropdown-item active" data-account="123456789012">Current</div>
            <table><tr><th>Период</th><th>Баланс на начало</th><th>Начислено</th><th>Оплачено</th><th>Баланс на конец</th></tr>
            <tr><td>Октябрь 2026</td><td>− 600,00 ₽</td><td>132,44 ₽</td><td>0,00 ₽</td><td>− 732,44 ₽</td></tr></table>
            </body></html>
        """.trimIndent()
        val balance = ProfilePageParser().parse(html, url).dashboard.balance
        assertEquals(BalanceKind.DEBT, balance.headlineKind)
        assertEquals(732.44, balance.headline!!.rubles, 0.001)
        assertEquals(-600.0, balance.debtAtPeriodStart!!.rubles, 0.001)
    }

    @Test fun sectionPageWithoutSettlementsDoesNotReportZeroBalance() {
        val html = """
            <html><body><div class="dropdown-item active" data-account="123456789012">Current</div>
            <div class="month-item"><div class="month-name">Октябрь 2026</div>
            <button onclick="downloadReceipt('2026-10')">PDF</button></div></body></html>
        """.trimIndent()
        val balance = ProfilePageParser().parse(html, url).dashboard.balance
        assertNull(balance.headline)
        assertEquals(BalanceKind.UNKNOWN, balance.headlineKind)
    }

    @Test fun meterKeysFollowEquipmentNotPosition() {
        fun card(uuid: String, serial: String) = """
            <div class="meter-reading-card">
              <div class="meter-detail"><span class="meter-label">Номер счетчика</span><span class="meter-value">$serial</span></div>
              <form class="reading-form" onsubmit="return submitMeterReading(event, '$uuid', 0)">
                <input name="abonentUuid" type="hidden" value="22222222-2222-4222-8222-222222222222"/>
              </form>
            </div>
        """
        val a = "11111111-1111-4111-8111-111111111111"
        val b = "33333333-3333-4333-8333-333333333333"
        val head = """<html><body><div class="dropdown-item active" data-account="123456789012">Current</div>"""
        val first = ProfilePageParser().parse(head + card(a, "1001") + card(b, "2002") + "</body></html>", url)
        val swapped = ProfilePageParser().parse(head + card(b, "2002") + card(a, "1001") + "</body></html>", url)
        val keyA = first.dashboard.meters.first { it.serialNumber == "1001" }.operationKey
        assertEquals(keyA, swapped.dashboard.meters.first { it.serialNumber == "1001" }.operationKey)
        assertNotEquals(keyA, first.dashboard.meters.first { it.serialNumber == "2002" }.operationKey)
        assertEquals(a, swapped.operationContext.meters[keyA]?.equipmentUuid)
    }

    @Test fun lastReadingIsReadFromQuotedAndReorderedJson() {
        val uuid = "11111111-1111-4111-8111-111111111111"
        val html = """
            <html><body><div class="dropdown-item active" data-account="123456789012">Current</div>
            <div class="meter-reading-card">
              <form class="reading-form" onsubmit="return submitMeterReading(event, '$uuid', 0)">
                <input name="abonentUuid" type="hidden" value="22222222-2222-4222-8222-222222222222"/>
              </form>
            </div>
            <script>const pokazaniaData = {counters: [{"last_reading": "1 024,5", "uuid": "$uuid"}]};</script>
            </body></html>
        """.trimIndent()
        val meter = ProfilePageParser().parse(html, url).dashboard.meters.single()
        assertNotNull(meter.lastReading)
        assertEquals(1024.5, meter.lastReading!!, 0.0001)
    }

    @Test fun footerSupportEmailIsNotTheSubscriberEmail() {
        val html = """
            <html><body><div class="dropdown-item active" data-account="123456789012">Current</div>
            <p>ФИО: Тестовый Абонент</p>
            <footer>Поддержка: support@chmng.example</footer></body></html>
        """.trimIndent()
        val parsed = ProfilePageParser().parse(html, url)
        assertNull(parsed.dashboard.profile.email)
        assertNull(parsed.operationContext.electronicReceipt)
    }
}
