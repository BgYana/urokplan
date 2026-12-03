package urokplan.transport.clients

import io.grpc.Channel
import urokplan.relationships.application.RelationshipsApi
import urokplan.rpc.RelationshipsRpcGrpc
import urokplan.transport.mapping.uuid
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class RelationshipsRpcClient(
    private val channel: () -> Channel,
) : RelationshipsApi {
    override fun hasActiveLearningConnection(
        teacherId: UUID,
        studentId: UUID,
    ): Boolean =
        readRpc { remaining ->
            RelationshipsRpcGrpc
                .newBlockingStub(channel())
                .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)
                .hasLearningConnection(pair(teacherId, studentId))
                .value
        }

    override fun findActiveGuardianStudentIds(parentId: UUID): Set<UUID> =
        readRpc { remaining ->
            RelationshipsRpcGrpc
                .newBlockingStub(channel())
                .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)
                .guardianStudents(id(parentId))
                .valuesList
                .map { it.uuid() }
                .toSet()
        }
}
