package app.gaslk.core.network

class SessionExpiredException : RuntimeException("Backend session expired")
class BackendCompatibilityException(message: String) : RuntimeException(message)
class AuthenticationRejectedException(message: String = "Authentication rejected") : RuntimeException(message)
class BackendHttpException(val status: Int) : RuntimeException("Backend HTTP $status")
class BackendOperationException(message: String) : RuntimeException(message)
class MissingOperationContextException(message: String) : RuntimeException(message)
