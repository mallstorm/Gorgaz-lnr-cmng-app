package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CurrentCabinetParserTest {
    @Test fun parsesServerSettlementHistoryWithoutDerivingAmounts() {
        val html = """
            <html><body><div class="dropdown-item active" data-account="123456789012">Current</div>
            <table class="payment-history"><tr><th>Период</th><th>Баланс на начало</th><th>Начислено</th><th>Объём (м³)</th><th>Оплачено</th><th>Баланс на конец</th></tr>
            <tr><td>Сентябрь 2026</td><td>+ 639,41 ₽</td><td>49,61 ₽</td><td>8 м³</td><td>0,00 ₽</td><td>+ 589,80 ₽</td></tr>
            <tr><td>Август 2026</td><td>- 732,44 ₽</td><td>—</td><td>118 м³</td><td>74,42 ₽</td><td>- 732,44 ₽</td></tr>
            </table></body></html>
        """.trimIndent()
        val result = ProfilePageParser().parse(html, "https://luganskgaz.chmng.ru/lk/profile.php?account=123456789012".toHttpUrl())
        assertEquals(2, result.dashboard.billingHistory.size)
        assertEquals("Сентябрь 2026", result.dashboard.billingHistory.first().period)
        assertEquals(639.41, result.dashboard.billingHistory.first().openingBalance!!.rubles, 0.001)
        assertEquals(8.0, result.dashboard.billingHistory.first().volumeM3!!, 0.001)
        assertEquals(589.80, result.dashboard.billingHistory.first().closingBalance!!.rubles, 0.001)
    }

    @Test fun activeAccountMeterAndReceiptStayBoundToTheSameObject() {
        val equipment = "11111111-1111-4111-8111-111111111111"
        val abonent = "22222222-2222-4222-8222-222222222222"
        val html = """
            <html><body>
            <div class="dropdown-item" data-account="999999999999">Other</div>
            <div class="dropdown-item active" data-account="123456789012">Current</div>
            <div class="meter-reading-card">
              <div class="meter-detail"><span class="meter-label">Номер счетчика</span>
              <span class="meter-value">777111</span></div>
              <div class="meter-detail"><span class="meter-label">Следующая поверка</span>
              <span class="meter-value">01.07.2032</span></div>
              <form class="reading-form"
                onsubmit="return submitMeterReading(event, '$equipment', 0)">
                <input name="abonentUuid" type="hidden" value="$abonent"/>
              </form>
            </div>
            <div class="month-item"><div class="month-name">Август 2026</div>
              <button onclick="downloadReceipt('2026-08')">PDF</button></div>
            <script>const profileData = {abonentUuid: '$abonent',
              counters: [{"uuid":"$equipment","last_reading":123.5}]};</script>
            </body></html>
        """.trimIndent()
        val result = ProfilePageParser().parse(html, "https://luganskgaz.chmng.ru/lk/pokazaniya.php?account=123456789012".toHttpUrl())
        assertEquals("123456789012", result.dashboard.profile.accountNumber)
        assertEquals(2, result.dashboard.accounts.size)
        assertEquals(1, result.dashboard.meters.size)
        assertEquals(123.5, result.dashboard.meters.first().lastReading!!, 0.001)
        assertNotNull(result.operationContext.meters[result.dashboard.meters.first().operationKey])
        assertEquals(abonent, result.operationContext.meters[result.dashboard.meters.first().operationKey]?.abonentUuid)
        assertEquals("gaslk-receipt://month/2026-08?account=123456789012", result.dashboard.receipts.single().url)
    }
}
