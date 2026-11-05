package app.gaslk.core.network

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MutationResponseClassifierTest {
    private val json = Json

    @Test
    fun explicitResultSuccessIsAccepted() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"result":"success"}"""))
        assertEquals(MutationAck.SUCCESS, result.ack)
    }

    @Test
    fun booleanSuccessIsAccepted() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"success":true,"message":"ok"}"""))
        assertEquals(MutationAck.SUCCESS, result.ack)
        assertEquals("ok", result.message)
    }

    @Test
    fun booleanResultIsAccepted() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"result":true}"""))
        assertEquals(MutationAck.SUCCESS, result.ack)
    }

    @Test
    fun explicitStatusIsAccepted() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"status":"ok"}"""))
        assertEquals(MutationAck.SUCCESS, result.ack)
    }

    @Test
    fun errorFieldIsRejected() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"error":"bad request"}"""))
        assertEquals(MutationAck.REJECTED, result.ack)
    }

    @Test
    fun missingAckIsUnknownNotSuccess() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"message":"processed"}"""))
        assertEquals(MutationAck.UNKNOWN, result.ack)
        assertEquals("processed", result.message)
    }

    @Test
    fun scalarPayloadIsUnknown() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("true"))
        assertEquals(MutationAck.UNKNOWN, result.ack)
        assertNull(result.message)
    }

    @Test
    fun phpFalsyErrorDoesNotRejectExplicitSuccess() {
        listOf(
            """{"error":false,"success":true}""",
            """{"error":0,"success":true}""",
            """{"error":"","result":"success"}""",
            """{"error":null,"status":"ok"}""",
            """{"error":[],"success":"1"}""",
            """{"errors":{},"success":"true"}""",
        ).forEach { payload ->
            assertEquals(payload, MutationAck.SUCCESS, MutationResponseClassifier.classify(json.parseToJsonElement(payload)).ack)
        }
    }

    @Test
    fun truthyErrorRejectsEvenWithSuccessFlag() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"error":true,"success":true,"message":"Нет доступа"}"""))
        assertEquals(MutationAck.REJECTED, result.ack)
        assertEquals("Нет доступа", result.message)
    }

    @Test
    fun errorArrayMessagesAreJoined() {
        val result = MutationResponseClassifier.classify(json.parseToJsonElement("""{"errors":["Неверная сумма"]}"""))
        assertEquals(MutationAck.REJECTED, result.ack)
        assertEquals("Неверная сумма", result.message)
    }

    @Test
    fun hasErrorTreatsPhpFalsyValuesAsNoError() {
        listOf("false", "0", "\"\"", "null", "[]").forEach { raw ->
            assertEquals(raw, false, MutationResponseClassifier.hasError(json.parseToJsonElement(raw)))
        }
        assertEquals(true, MutationResponseClassifier.hasError(json.parseToJsonElement("\"bad\"")))
    }
}
