package urokplan.scheduling.application

import java.util.UUID

internal data class ResolvedParticipant(
    val studentId: UUID,
    val priceMinor: Long,
)
