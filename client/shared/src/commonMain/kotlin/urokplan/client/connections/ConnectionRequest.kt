package urokplan.client.connections

import kotlinx.serialization.Serializable
import urokplan.client.auth.Account

@Serializable
data class ConnectionRequest(val id: String, val status: String, val requester: Account, val owner: Account, val student: Account)
