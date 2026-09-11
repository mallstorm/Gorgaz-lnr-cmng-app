package app.gaslk.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthSessionTest {
    @Test fun loginRequestsRememberAndConfirmsRedirectBeforeReturning() = runBlocking {
        val disk = mutableMapOf<String, String>()
        val jar = PersistentCookieJar(Json, { disk[it] }, { key, value -> disk[key] = value; true }, { disk.remove(it); true })
        var posted = false
        var confirmed = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("fixture")
            when {
                request.method == "POST" -> {
                    val form = request.body as FormBody
                    val fields = (0 until form.size).associate { form.name(it) to form.value(it) }
                    assertEquals("Y", fields["USER_REMEMBER"])
                    assertEquals("fixture-password", fields["USER_PASSWORD"])
                    posted = true
                    response.code(302).header("Location", "/lk/profile.php").body("".toResponseBody())
                }
                posted -> {
                    confirmed = true
                    response.code(200).body("История показаний".toResponseBody())
                }
                else -> response.code(200).body("login page".toResponseBody())
            }.build()
        }.build()
        AuthGateway(client, jar, SessionContext(), OperationContextStore()).login("fixture", "fixture-password")
        assertTrue(confirmed)
        assertTrue(disk.values.none { "fixture-password" in it })
    }

    @Test(expected = AuthenticationRejectedException::class)
    fun redirectBackToLoginIsNotSuccessfulAuthentication() = runBlocking {
        val jar = PersistentCookieJar(Json, { null }, { _, _ -> true }, { true })
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("fixture")
                .apply {
                    if (chain.request().method == "POST") {
                        code(302).header("Location", "/lk/").body("".toResponseBody())
                    } else {
                        code(200).body("USER_PASSWORD AUTH_FORM profile.php".toResponseBody())
                    }
                }.build()
        }.build()
        AuthGateway(client, jar, SessionContext(), OperationContextStore()).login("fixture", "password")
    }
}
