package app.gaslk.core.network.parsers

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class CurrentSiteObjectParserTest {
    @Test fun receiptContextUsesCurrentUserDataObject() {
        val accountUuid = "11111111-1111-1111-1111-111111111111"
        val html = """
            <div class="dropdown-item active" data-account="123456789012">ЛС 123456789012</div>
            <div class="month-item"><div class="month-name">Август 2026</div>
              <button onclick="downloadReceipt('2026-08')">PDF</button></div>
            <script>
              const currentUserData = { uuid: '$accountUuid', accountNumber: '123456789012' };
              const unrelated = { abonentUuid: '22222222-2222-2222-2222-222222222222' };
            </script>
        """.trimIndent()

        val parsed = ProfilePageParser().parse(
            html,
            "https://luganskgaz.chmng.ru/lk/kvitanci.php".toHttpUrl(),
        )

        assertEquals(accountUuid, parsed.operationContext.payment?.accountUuid)
        assertEquals("123456789012", parsed.operationContext.payment?.accountNumber)
    }
}
