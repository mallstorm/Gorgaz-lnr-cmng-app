package app.gaslk.core.network

import java.io.IOException

/**
 * Determines whether a failed mutating request may still have reached the backend.
 * In that case UI must verify server state before allowing a blind retry.
 */
object MutationFailurePolicy {
    fun outcomeMayBeUnknown(error: Throwable): Boolean = when (error) {
        is IOException -> true
        is BackendCompatibilityException -> true
        is BackendHttpException -> error.status >= 500
        else -> false
    }
}
