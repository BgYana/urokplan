package urokplan.identity.application

interface IdentityAuthentication {
    fun resolveSession(token: String): AuthenticatedSession?
}
