package app.gaslk.core.network

import java.io.IOException

/**
 * Converts infrastructure failures into stable, non-technical Russian messages for the UI.
 * Sensitive backend details, stack traces, response bodies and raw HTTP codes must never be exposed here.
 *
 * Feature modules may provide contextual copy, but the exception itself is never rendered directly.
 */
object UserFacingErrorMapper {
    fun message(
        error: Throwable,
        cachedDataAvailable: Boolean = false,
        fallback: String = "Не удалось выполнить операцию. Попробуйте ещё раз.",
        networkFallback: String? = null,
        operationRejectedFallback: String? = null,
        compatibilityFallback: String? = null,
        missingContextFallback: String? = null,
        authenticationFallback: String? = null,
    ): String = when (error) {
        is SessionExpiredException -> "Сессия завершилась. Войдите повторно."
        is BackendCompatibilityException -> compatibilityFallback
            ?: "Сервис изменил формат данных или запросил дополнительную проверку. Требуется обновление или повторная проверка."
        is AuthenticationRejectedException -> authenticationFallback
            ?: "Не удалось выполнить вход. Проверьте данные авторизации."
        is MissingOperationContextException -> missingContextFallback
            ?: "Не удалось подготовить операцию. Обновите данные личного кабинета и повторите попытку."
        is BackendOperationException -> operationRejectedFallback
            ?: "Сервис не подтвердил операцию. Данные не были отмечены как успешно отправленные."
        is BackendHttpException -> when {
            error.status == 429 -> "Сервис временно ограничил количество запросов. Повторите попытку позже."
            error.status >= 500 -> "Сервис временно недоступен. Попробуйте ещё раз позже."
            else -> "Сервис вернул ошибку при обработке запроса."
        }
        is IOException -> networkFallback ?: if (cachedDataAvailable) {
            "Нет подключения к сервису. Показаны последние сохранённые данные."
        } else {
            "Нет подключения к сервису. Сохранённых данных пока нет."
        }
        else -> fallback
    }
}
