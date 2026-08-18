package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import app.gaslk.core.network.BackendOperationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class GuestReadingsResponseParserTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val parser = GuestReadingsResponseParser()

    @Test
    fun parsesMeters() {
        val response = json.parseToJsonElement(
            """{"meters":[{"uuid":"m1","name":"СГБ","serial":"123"},{"uuid":"m2","name":"СГБ","serial":"456"}]}""",
        )
        val meters = parser.parseMeters(response)
        assertEquals(2, meters.size)
        assertEquals("m1", meters[0].uuid)
        assertEquals("123", meters[0].serial)
    }

    @Test
    fun verificationRequiresRecoveredRuntimeFields() {
        val response = json.parseToJsonElement(
            """{"abonentUuid":"a1","equipmUuid":"m1","beforeValue":"732","pay":"runtime","date":"18.08.2026"}""",
        )
        val result = parser.parseVerification(
            response,
            branchLabel = "Луганскгаз",
            managementLabel = "Луганское управление",
            accountNumber = "123456789012",
            newValue = "740",
            dateFallback = "18.08.2026",
            base = "lnr",
        )
        assertEquals("732", result.beforeValue)
        assertEquals("740", result.newValue)
        assertEquals("a1", result.abonentUuid)
        assertEquals("m1", result.equipmUuid)
    }

    @Test(expected = BackendCompatibilityException::class)
    fun verificationFailsClosedWithoutAbonentUuid() {
        val response = json.parseToJsonElement(
            """{"equipmUuid":"m1","beforeValue":"732","pay":"runtime"}""",
        )
        parser.parseVerification(
            response,
            "Луганскгаз",
            "Луганское управление",
            "123456789012",
            "740",
            "18.08.2026",
            "lnr",
        )
    }

    @Test
    fun finalSubmissionRequiresExplicitSuccess() {
        val response = json.parseToJsonElement("""{"success":true,"message":"Ваши показания приняты!"}""")
        assertEquals("Ваши показания приняты!", parser.parseSubmission(response).message)
    }

    @Test(expected = BackendCompatibilityException::class)
    fun finalSubmissionDoesNotTreatUnknownPayloadAsSuccess() {
        parser.parseSubmission(json.parseToJsonElement("""{"message":"processed"}"""))
    }

    @Test(expected = BackendOperationException::class)
    fun explicitBackendErrorIsRejected() {
        parser.parseMeters(json.parseToJsonElement("""{"error":"bad request"}"""))
    }
}
