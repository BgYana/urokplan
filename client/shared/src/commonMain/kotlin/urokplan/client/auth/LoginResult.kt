package urokplan.client.auth

import kotlinx.serialization.Serializable

@Serializable
data class LoginResult(val accessToken: String, val account: Account)
