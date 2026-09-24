package app.gaslk.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthSessionTest {
    @Test fun loginUsesCurrentAjaxAndConfirmsProfileBeforeReturning() = runBlocking {
        val disk = mutableMapOf<String, String>()
        val jar = PersistentCookieJar(Json, { disk[it] }, { key, value -> disk[key] = value; true }, { disk.remove(it); true })
        var posted = false
        var confirmed = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("fixture")
            when (request.url.encodedPath) {
                "/local/ajax/auth.php" -> {
                    assertTrue(request.body is MultipartBody)
                    val buffer = Buffer()
                    request.body!!.writeTo(buffer)
                    val encoded = buffer.readUtf8()
                    assertTrue(encoded.contains("name=\"username\""))
                    assertTrue(encoded.contains("name=\"remember\""))
                    assertTrue(encoded.contains("fixture-password"))
                    posted = true
                    response.code(200).body("""{"success":true,"message":"OK"}""".toResponseBody())
                }
                "/lk/profile.php" -> {
                    confirmed = posted
                    response.code(200).body(
                        "<div class='dropdown-item active' data-account='123456789012'>ЛС 123456789012</div>".toResponseBody()
                    )
                }
                else -> response.code(200).body("<form id='loginForm'>Login</form>".toResponseBody())
            }.build()
        }.build()
        AuthGateway(client, jar, SessionContext(), OperationContextStore()).login("fixture", "fixture-password")
        assertTrue(confirmed)
        assertTrue(disk.values.none { "fixture-password" in it })
    }

    @Test(expected = AuthenticationRejectedException::class)
    fun ajaxSuccessWithoutAnAuthenticatedProfileIsRejected() = runBlocking {
        val jar = PersistentCookieJar(Json, { null }, { _, _ -> true }, { true })
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("fixture")
                .code(200)
                .body(
                    if (chain.request().url.encodedPath == "/local/ajax/auth.php") {
                        """{"success":true}""".toResponseBody()
                    } else {
                        "<form id='loginForm'><input id='password' type='password'/></form>".toResponseBody()
                    }
                ).build()
        }.build()
        AuthGateway(client, jar, SessionContext(), OperationContextStore()).login("fixture", "password")
        Unit
    }
}
