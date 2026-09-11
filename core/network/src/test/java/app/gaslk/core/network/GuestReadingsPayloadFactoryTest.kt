package app.gaslk.core.network

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class GuestReadingsPayloadFactoryTest {
    private val factory = GuestReadingsPayloadFactory()
    private val fields = GuestReadingsFieldNames(
        branch = "branch",
        management = "management",
        account = "account-number",
        reading = "meter-new",
        meter = "equipmUuid",
        captchaCode = "captcha_code",
        captchaWord = "captcha_word",
        consent = "consent",
        consentValue = "Y",
    )
    private val branch = GuestBranchOption("lugansk", "Луганскгаз", "lnr")

    @Test fun meterLookupUsesRecoveredThreeFieldContract() {
        val payload = factory.meters("123456789012", branch, fields)
        assertEquals(JsonPrimitive(1), payload["listMeters"])
        assertEquals(JsonPrimitive("123456789012"), payload["account-number"])
        assertEquals(JsonPrimitive("lnr"), payload["base"])
        assertEquals(3, payload.size)
    }

    @Test fun verificationUsesNamesParsedFromOfficialForm() {
        val payload = factory.verify(
            branch = branch,
            management = GuestManagementOption("lug-city", "Луганское управление", "lnr"),
            accountNumber = "123456789012",
            newValue = "740",
            meter = GuestMeter("meter-uuid", "СГБ", "123"),
            captchaCode = "captcha-token",
            captchaWord = "A7K9",
            fields = fields,
        )
        assertEquals(JsonPrimitive("lugansk"), payload["branch"])
        assertEquals(JsonPrimitive("lug-city"), payload["management"])
        assertEquals(JsonPrimitive("meter-uuid"), payload["equipmUuid"])
        assertEquals(JsonPrimitive("captcha-token"), payload["captcha_code"])
        assertEquals(JsonPrimitive("Y"), payload["consent"])
    }

    @Test fun finalPayloadContainsNoCaptchaOrPayToken() {
        val payload = factory.submit(
            GuestReadingVerification(
                branchLabel = "Луганскгаз",
                managementLabel = "Луганское управление",
                accountNumber = "123456789012",
                beforeValue = "732",
                newValue = "740",
                date = "18.08.2026",
                abonentUuid = "a1",
                equipmUuid = "m1",
                pay = "runtime-only",
                base = "lnr",
            ),
        )
        assertEquals(JsonPrimitive(1), payload["sendEquipments"])
        assertEquals(JsonPrimitive("732"), payload["meter-before"])
        assertEquals(JsonPrimitive("740"), payload["meter-new"])
        assertFalse(payload.containsKey("pay"))
        assertFalse(payload.containsKey("captcha_word"))
    }
}
