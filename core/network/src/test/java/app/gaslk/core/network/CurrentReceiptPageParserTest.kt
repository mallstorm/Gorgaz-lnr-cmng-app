package app.gaslk.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrentReceiptPageParserTest {
    private val uuid = "11111111-2222-4333-8444-555555555555"
    private val html = """
        <div class='dropdown-item' data-account='899999999901'>Other</div>
        <div class='dropdown-item active' data-account='899999999902'>Active</div>
        <script>const currentUserData = {
            uuid: "$uuid", accountNumber: "899999999902", userId: 1
        };</script>
    """.trimIndent()

    @Test fun receiptUuidComesFromCurrentUserData() {
        assertEquals(uuid, CurrentReceiptPageParser.accountUuid(html, "899999999902"))
    }

    @Test(expected = BackendCompatibilityException::class)
    fun refusesUuidFromAnotherAccount() {
        CurrentReceiptPageParser.accountUuid(html, "899999999901")
    }

    @Test(expected = BackendCompatibilityException::class)
    fun refusesMismatchedScriptAccount() {
        val mismatch = html.replace("accountNumber: \"899999999902\"", "accountNumber: \"899999999901\"")
        CurrentReceiptPageParser.accountUuid(mismatch, "899999999902")
    }
}
