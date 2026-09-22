package app.gaslk.core.network

enum class BackendPageKind { CONTENT, LOGIN, DDOS_GUARD }

/**
 * Classifies only transport-level page states that must be handled before HTML domain parsing.
 * CONTENT deliberately includes unknown pages; the domain parser remains responsible for rejecting incompatible markup.
 */
object BackendPageClassifier {
    fun classify(html: String): BackendPageKind = when {
        ChallengeDetector.isDdosGuardPage(html) -> BackendPageKind.DDOS_GUARD
        looksLikeLogin(html) -> BackendPageKind.LOGIN
        else -> BackendPageKind.CONTENT
    }

    internal fun looksLikeLogin(html: String): Boolean {
        val text = html.lowercase()
        val hasPasswordField = "user_password" in text || "name=\"password\"" in text || "name='password'" in text || "id=\"password\"" in text
        val hasAuthMarker = "auth_form" in text || "authorization" in text || "авторизац" in text || "id=\"loginform\"" in text
        return hasPasswordField && hasAuthMarker
    }
}
