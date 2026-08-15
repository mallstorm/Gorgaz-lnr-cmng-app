package app.gaslk.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountFormResponseClassifierTest {
    @Test
    fun successBannerIsAccepted() {
        val result = AccountFormResponseClassifier.classify("<div class='alert-success'>Лицевой счёт успешно добавлен</div>")
        assertEquals(AccountFormAck.SUCCESS, result.ack)
    }

    @Test
    fun errorBannerIsRejected() {
        val result = AccountFormResponseClassifier.classify("<div class='alert-danger'>Данные не совпадают</div>")
        assertEquals(AccountFormAck.REJECTED, result.ack)
    }

    @Test
    fun neutralReloadIsUnknown() {
        val result = AccountFormResponseClassifier.classify("<html><body><h1>Мои объекты</h1><form></form></body></html>")
        assertEquals(AccountFormAck.UNKNOWN, result.ack)
    }

    @Test
    fun genericHelpTextWithWordErrorIsNotAutomaticallyRejected() {
        val result = AccountFormResponseClassifier.classify("<p>Если возникла ошибка подключения, попробуйте позднее.</p>")
        assertEquals(AccountFormAck.UNKNOWN, result.ack)
    }
}
