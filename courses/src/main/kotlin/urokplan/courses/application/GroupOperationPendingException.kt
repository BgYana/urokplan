package urokplan.courses.application

import java.util.UUID

class GroupOperationPendingException(
    val operationId: UUID,
    cause: Throwable,
) : RuntimeException("group_operation_pending", cause)
