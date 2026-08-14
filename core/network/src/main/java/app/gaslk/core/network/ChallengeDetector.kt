package app.gaslk.core.network

object ChallengeDetector {
    fun isDdosGuardPage(html: String): Boolean {
        val s = html.lowercase()
        return "ddos-guard" in s || "__ddg" in s || "check.ddos-guard" in s
    }
}
