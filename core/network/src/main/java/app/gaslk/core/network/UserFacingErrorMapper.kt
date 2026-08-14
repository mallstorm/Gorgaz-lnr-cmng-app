package app.gaslk.core.network

import java.io.IOException

/**
 * Converts infrastructure failures into stable, non-technical Russian messages for the UI.
 * Sensitive backend details, stack traces and response bodies must never be exposed here.
 */
object UserFacingErrorMapper {
    fun message(error: Throwable, cachedDataAvailable: Boolean = false): String = when (error) {
        is SessionExpiredException -> "Сессия завершилась. Войдите повторно."
        is BackendCompatibilityException -> "Сервис изменил формат данных или запросил дополнительную проверку. Требуется обновление или повторная проверка."
        is AuthenticationRejectedException -> "Не удалось выполнить вход. Проверьте данные авторизации."
        is MissingOperationContextException -> "Не удалось подготовить операцию. Обновите данные личного кабинета и повторите попытку."
        is BackendOperationException -> "Сервис не подтвердил операцию. Данные не были отмечены как успешно отправленные."
        is BackendHttpException -> when {
            error.status == 429 -> "Сервис временно ограничил количество запросов. Повторите попытку позже."
            error.status >= 500 -> "Сервис временно недоступен. Попробуйте ещё раз позже."
            else -> "Сервис вернул ошибку при обработке запроса."
        }
        is IOException -> if (cachedDataAvailable) {
            "Нет подключения к сервису. Показаны последние сохранённые данные."
        } else {
            "Нет подключения к сервису. Сохранённых данных пока нет."
        }
        else -> "Не удалось выполнить операцию. Попробуйте ещё раз."
    }
}
