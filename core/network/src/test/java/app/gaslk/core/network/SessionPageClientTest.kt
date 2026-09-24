package app.gaslk.core.network

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlinx.coroutines.runBlocking

class SessionPageClientTest {
    private val initial = Request.Builder().url("https://luganskgaz.chmng.ru/lk/profile.php").build()

    @Test fun followsRenewalRedirectToFinalPage() = runBlocking {
        val paths = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            paths += chain.request().url.encodedPath
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .message("fixture").body("fixture".toResponseBody())
                .apply {
                    when (paths.size) {
                        1 -> code(302).header("Location", "/lk/")
                        2 -> code(302).header("Location", "/lk/profile.php")
                        else -> code(200)
                    }
                }.build()
        }.build()
        SessionPageClient(client).get(initial).use { assertEquals(200, it.code) }
        assertEquals(listOf("/lk/profile.php", "/lk/", "/lk/profile.php"), paths)
    }

    @Test(expected = BackendCompatibilityException::class)
    fun rejectsExternalRedirectBeforeSendingCookies() = runBlocking { redirect("https://example.invalid/lk/") }

    @Test(expected = BackendCompatibilityException::class)
    fun rejectsHttpDowngrade() = runBlocking { redirect("http://luganskgaz.chmng.ru/lk/") }

    @Test(expected = BackendCompatibilityException::class)
    fun rejectsLoopInsteadOfDeclaringSessionExpired() = runBlocking { redirect("/lk/profile.php") }

    @Test(expected = BackendCompatibilityException::class)
    fun rejectsUnboundedRedirectChain() = runBlocking {
        var count = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .message("fixture").code(302).header("Location", "/lk/?step=${++count}")
                .body("".toResponseBody()).build()
        }.build()
        SessionPageClient(client).get(initial).close()
    }

    private suspend fun redirect(location: String) {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .message("fixture").code(302).header("Location", location)
                .body("".toResponseBody()).build()
        }.build()
        SessionPageClient(client).get(initial).close()
    }
}
