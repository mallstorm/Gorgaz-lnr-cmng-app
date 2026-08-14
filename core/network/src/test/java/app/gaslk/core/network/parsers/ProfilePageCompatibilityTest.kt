package app.gaslk.core.network.parsers

import app.gaslk.core.network.BackendCompatibilityException
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Test

class ProfilePageCompatibilityTest {
    @Test(expected = BackendCompatibilityException::class)
    fun rejectsUnrecognizedProfileMarkup() {
        ProfilePageParser().parse(
            "<html><body><main>Unexpected service page</main></body></html>",
            "https://luganskgaz.chmng.ru/lk/profile.php".toHttpUrl(),
        )
    }
}
