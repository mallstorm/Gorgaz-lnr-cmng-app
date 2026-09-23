package app.gaslk.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class ElectronicReceiptGatewayTest {
    @Test fun enableMatchesCurrentTwoStepBrowserContract() = runBlocking {
        val requests = mutableListOf<Map<String, String>>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = request.body as FormBody
            requests += (0 until body.size).associate { body.name(it) to body.value(it) }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .message("fixture")
                .code(200)
                .body("""{"success":true}""".toResponseBody())
                .build()
        }.build()
        val contextStore = OperationContextStore().apply {
            replace(
                BackendOperationContext(
                    accountNumber = "123456789012",
                    electronicReceipt = ElectronicReceiptOperationContext(
                        userId = "",
                        payToken = "",
                        abonentUuid = "11111111-2222-4333-8444-555555555555",
                        accountNumber = "123456789012",
                        email = "user@example.test",
                    ),
                ),
            )
        }

        ElectronicReceiptGateway(ResponsePhpClient(client, Json), contextStore)
            .setEnabled(true, "123456789012")

        assertEquals(
            mapOf(
                "action" to "update_profile",
                "notify_enable" to "1",
                "notify_email" to "user@example.test",
            ),
            requests[0],
        )
        assertEquals(
            mapOf(
                "action" to "update_notifications",
                "account" to "123456789012",
                "abonent_uuid" to "11111111-2222-4333-8444-555555555555",
                "email" to "user@example.test",
                "enable" to "1",
            ),
            requests[1],
        )
    }
}
