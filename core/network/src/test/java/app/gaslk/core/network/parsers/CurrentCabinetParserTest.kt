package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CurrentCabinetParserTest {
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
        assertNotNull(result.operationContext.meters["meter-0"])
        assertEquals(abonent, result.operationContext.meters["meter-0"]?.abonentUuid)
        assertEquals("gaslk-receipt://month/2026-08?account=123456789012", result.dashboard.receipts.single().url)
    }
}
