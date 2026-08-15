package app.gaslk.core.network

import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class ResponsePhpClientTest {
    private val parser = ResponsePhpClient(OkHttpClient(), Json { ignoreUnknownKeys = true })

    @Test fun successMessageUsesMessageField() {
        val element = Json.parseToJsonElement("""{"result":"success","message":"Готово"}""")
        assertEquals("Готово", parser.successMessage(element, "fallback"))
    }

    @Test(expected = BackendOperationException::class)
    fun throwIfErrorRejectsBackendError() {
        parser.throwIfError(Json.parseToJsonElement("""{"error":"Операция запрещена"}"""))
    }

    @Test fun requireExplicitSuccessAcceptsPositiveAck() {
        val summary = parser.requireExplicitSuccess(Json.parseToJsonElement("""{"result":"success"}"""))
        assertEquals(MutationAck.SUCCESS, summary.ack)
    }

    @Test(expected = BackendOperationException::class)
    fun requireExplicitSuccessRejectsExplicitError() {
        parser.requireExplicitSuccess(Json.parseToJsonElement("""{"result":"error","message":"Отклонено"}"""))
    }

    @Test(expected = BackendCompatibilityException::class)
    fun requireExplicitSuccessRejectsUnknownAck() {
        parser.requireExplicitSuccess(Json.parseToJsonElement("""{"message":"Запрос обработан"}"""))
    }
}
