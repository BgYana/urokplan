package urokplan.courses.application

import java.util.UUID

interface GroupOperationQueries {
    fun getOperation(
        actorId: UUID,
        operationId: UUID,
    ): GroupOperationView
}
