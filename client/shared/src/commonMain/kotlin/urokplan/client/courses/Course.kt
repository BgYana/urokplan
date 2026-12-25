package urokplan.client.courses

import kotlinx.serialization.Serializable
import urokplan.client.auth.Account

@Serializable
data class Course(val id: String, val title: String, val subject: String, val format: String, val teacher: Account, val callLink: String? = null)
