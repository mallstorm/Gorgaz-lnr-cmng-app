package app.gaslk.core.network

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PaymentRejectionTextTest {
    @Test fun serverMessageIsShown() {
        val json = Json.parseToJsonElement("""{"success":false,"message":"Минимальная сумма 10 ₽"}""")
        val summary = MutationResponseClassifier.classify(json)
        assertEquals("Минимальная сумма 10 ₽", PaymentGateway.rejectionText(summary.message, json))
    }

    @Test fun bareRejectionShowsCompactReplyWithoutTokens() {
        val json = Json.parseToJsonElement("""{"success":false,"payToken":"secret","code":42}""")
        val summary = MutationResponseClassifier.classify(json)
        val text = PaymentGateway.rejectionText(summary.message, json)
        assertEquals("Ответ сервера: {\"success\":false,\"code\":42}", text)
        assertFalse(text.contains("secret"))
    }
}
