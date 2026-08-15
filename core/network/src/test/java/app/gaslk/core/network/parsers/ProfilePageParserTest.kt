package app.gaslk.core.network.parsers

import app.gaslk.core.model.BalanceKind
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class ProfilePageParserTest {
    @Test fun parsesSanitizedProfileFixture() {
        val html = requireNotNull(javaClass.classLoader?.getResource("profile_fixture.html")).readText()
        val parsed = ProfilePageParser().parse(html, "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl())
        val d = parsed.dashboard
        assertEquals("000000000001", d.profile.accountNumber)
        assertEquals(42.2, d.profile.totalAreaM2!!, 0.001)
        assertEquals(2, d.profile.residentsCount)
        assertEquals(BalanceKind.OVERPAYMENT, d.balance.headlineKind)
        assertEquals(0.0, d.balance.debtAtPeriodStart!!.rubles, 0.001)
        assertEquals(123.45, d.balance.accrued!!.rubles, 0.001)
        assertEquals(12345.0, d.meters.single().lastReading!!, 0.001)
        assertEquals("0000000", d.meters.single().serialNumber)
        assertEquals(2, d.equipment.size)
        assertEquals("0339470", d.equipment.first().serialNumber)
        assertNull(d.equipment[1].serialNumber)
        assertNull(d.equipment[1].verificationDate)
        assertEquals(1, d.readings.size)
        assertEquals(1, d.receipts.size)
        assertEquals(true, d.electronicReceipt?.enabled)
        assertEquals("test@example.invalid", d.electronicReceipt?.email)
        assertTrue(d.receipts.single().url.endsWith(".pdf"))
        assertEquals(2, d.accounts.size)
        assertEquals("Тестовое МРУЭГХ Тестовый участок", d.serviceCenter!!.name)
        assertEquals(2, d.serviceCenter!!.phones.size)
        assertEquals("SANITIZED_SESSION_ID", parsed.sessid)
        assertEquals("SANITIZED_EQUIPMENT_UUID", parsed.operationContext.meters["meter-0"]?.equipmentUuid)
        assertEquals("SANITIZED_ABONENT_UUID", parsed.operationContext.meters["meter-0"]?.abonentUuid)
        assertEquals("SANITIZED_PAY_TOKEN", parsed.operationContext.meters["meter-0"]?.payToken)
        assertEquals("SANITIZED_ACCOUNT_UUID", parsed.operationContext.payment?.accountUuid)
        assertEquals("SANITIZED_DELETE_TARGET", parsed.operationContext.accounts?.deleteTargets?.get("000000000002"))
        assertEquals("test@example.invalid", parsed.operationContext.electronicReceipt?.email)
    }
}
