package app.gaslk.core.security

object RelockPolicy {
    fun shouldRelock(
        enabled: Boolean,
        timeoutSeconds: Int,
        backgroundedAtMillis: Long,
        foregroundedAtMillis: Long,
    ): Boolean {
        if (!enabled) return false
        val timeoutMillis = timeoutSeconds.coerceAtLeast(0) * 1_000L
        val elapsed = (foregroundedAtMillis - backgroundedAtMillis).coerceAtLeast(0L)
        return elapsed >= timeoutMillis
    }
}
