package urokplan.client.courses

import kotlinx.serialization.Serializable
import urokplan.client.auth.Account

@Serializable
data class Enrollment(val student: Account, val priceMinor: Long, val status: String)
