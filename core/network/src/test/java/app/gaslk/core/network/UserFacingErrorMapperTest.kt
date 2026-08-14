package app.gaslk.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UserFacingErrorMapperTest {
    @Test
    fun serverFailureDoesNotExposeStatusOrBackendDetails() {
        val text = UserFacingErrorMapper.message(BackendHttpException(503))
        assertTrue(text.contains("временно недоступен"))
        assertFalse(text.contains("503"))
        assertFalse(text.contains("HTTP"))
    }

    @Test
    fun offlineMessageMentionsCachedDataWhenAvailable() {
        val text = UserFacingErrorMapper.message(IOException("socket failed"), cachedDataAvailable = true)
        assertTrue(text.contains("сохранённые данные"))
        assertFalse(text.contains("socket"))
    }

    @Test
    fun sessionExpiryHasDedicatedMessage() {
        val text = UserFacingErrorMapper.message(SessionExpiredException())
        assertTrue(text.contains("Сессия завершилась"))
    }
}
