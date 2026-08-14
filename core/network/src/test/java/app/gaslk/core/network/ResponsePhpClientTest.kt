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
}
