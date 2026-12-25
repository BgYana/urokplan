package urokplan.client.connections

import kotlinx.serialization.Serializable
import urokplan.client.auth.Account

@Serializable
data class Connection(val id: String, val status: String, val owner: Account, val student: Account)
