package urokplan.client.schedule

import kotlinx.serialization.Serializable
import urokplan.client.auth.Account

@Serializable
data class LessonParticipant(val student: Account, val priceMinor: Long, val attendance: String)
