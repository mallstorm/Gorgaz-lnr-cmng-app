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
        assertEquals("SANITIZED_EQUIPMENT_UUID", parsed.operationContext.meters[d.meters.single().operationKey]?.equipmentUuid)
        assertEquals("SANITIZED_ABONENT_UUID", parsed.operationContext.meters[d.meters.single().operationKey]?.abonentUuid)
        assertEquals("SANITIZED_PAY_TOKEN", parsed.operationContext.meters[d.meters.single().operationKey]?.payToken)
        assertEquals("SANITIZED_ACCOUNT_UUID", parsed.operationContext.payment?.accountUuid)
        assertEquals("SANITIZED_DELETE_TARGET", parsed.operationContext.accounts?.deleteTargets?.get("000000000002"))
        assertEquals("test@example.invalid", parsed.operationContext.electronicReceipt?.email)
    }

    @Test fun keepsAllMetersAndDoesNotJoinAdjacentReadingNumbers() {
        val html = requireNotNull(
            javaClass.classLoader?.getResource("multi_meter_readings_fixture.html"),
        ).readText()
        val parsed = ProfilePageParser().parse(
            html,
            "https://luganskgaz.chmng.ru/lk/profile.php?open=pokazaniya".toHttpUrl(),
        )
        val dashboard = parsed.dashboard

        assertEquals(2, dashboard.meters.size)
        assertEquals(732.0, dashboard.meters[0].lastReading!!, 0.001)
        assertEquals(415.0, dashboard.meters[1].lastReading!!, 0.001)
        assertEquals(2, parsed.operationContext.meters.size)
        assertEquals(
            "SANITIZED_EQUIPMENT_A",
            parsed.operationContext.meters[dashboard.meters[0].operationKey]?.equipmentUuid,
        )
        assertEquals(
            "SANITIZED_EQUIPMENT_B",
            parsed.operationContext.meters[dashboard.meters[1].operationKey]?.equipmentUuid,
        )

        assertEquals(2, dashboard.readings.size)
        assertEquals("Счётчик газа A", dashboard.readings[0].meterName)
        assertEquals(732.0, dashboard.readings[0].value!!, 0.001)
        assertEquals(12.0, dashboard.readings[0].consumption!!, 0.001)
        assertEquals("Принято", dashboard.readings[0].status)
    }

    @Test fun currentEmailToggleIsRecognizedAndCanBeEnabled() {
        val html = """
            <div class="dropdown-item active" data-account="123456789012">123456789012</div>
            <h1>Электронные квитанции</h1>
            <form id="emailSettingsForm">
              <label>Получать квитанции на e-mail</label>
              <input type="checkbox" id="emailToggle" checked>
              <input type="email" id="emailInput" value="test@example.invalid" disabled>
            </form>
            <script>const currentUserData = {
              uuid: '11111111-2222-4333-8444-555555555555',
              accountNumber: '123456789012'
            };</script>
        """.trimIndent()

        val parsed = ProfilePageParser().parse(
            html,
            "https://luganskgaz.chmng.ru/lk/kvitanci.php?account=123456789012".toHttpUrl(),
        )

        assertEquals(true, parsed.dashboard.electronicReceipt?.enabled)
        assertEquals("test@example.invalid", parsed.dashboard.electronicReceipt?.email)
        assertEquals("11111111-2222-4333-8444-555555555555", parsed.operationContext.electronicReceipt?.abonentUuid)
    }

    @Test fun currentUncheckedEmailToggleIsRecognizedAsDisabled() {
        val html = """
            <div class="dropdown-item active" data-account="123456789012">123456789012</div>
            <h1>Электронные квитанции</h1>
            <input type="checkbox" id="emailToggle">
            <input type="email" id="emailInput" value="user@example.test">
        """.trimIndent()

        val parsed = ProfilePageParser().parse(
            html,
            "https://luganskgaz.chmng.ru/lk/kvitanci.php".toHttpUrl(),
        )

        assertEquals(false, parsed.dashboard.electronicReceipt?.enabled)
        assertEquals("user@example.test", parsed.dashboard.electronicReceipt?.email)
    }
}
