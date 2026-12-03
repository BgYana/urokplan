package urokplan.relationships.application

import java.util.UUID

interface RelationshipsApi {
    fun hasActiveLearningConnection(
        teacherId: UUID,
        studentId: UUID,
    ): Boolean

    fun findActiveGuardianStudentIds(parentId: UUID): Set<UUID>
}
