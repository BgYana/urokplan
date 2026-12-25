package urokplan.client.auth

import kotlinx.serialization.Serializable

@Serializable
data class Account(val publicId: String, val displayName: String, val roles: List<String> = emptyList()) {
    val teacher: Boolean get() = "TEACHER" in roles
}
