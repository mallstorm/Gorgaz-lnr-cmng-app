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
}
