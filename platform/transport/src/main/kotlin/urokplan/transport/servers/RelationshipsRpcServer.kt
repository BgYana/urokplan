package urokplan.transport.servers

import io.grpc.stub.StreamObserver
import urokplan.relationships.application.RelationshipsApi
import urokplan.rpc.Flag
import urokplan.rpc.Id
import urokplan.rpc.Ids
import urokplan.rpc.Pair
import urokplan.rpc.RelationshipsRpcGrpc
import urokplan.transport.mapping.uuid

fun relationshipsRpc(api: RelationshipsApi) =
    object : RelationshipsRpcGrpc.RelationshipsRpcImplBase() {
        override fun hasLearningConnection(
            request: Pair,
            observer: StreamObserver<Flag>,
        ) = reply(observer) {
            Flag.newBuilder().setValue(api.hasActiveLearningConnection(request.first.uuid(), request.second.uuid())).build()
        }

        override fun guardianStudents(
            request: Id,
            observer: StreamObserver<Ids>,
        ) = reply(observer) {
            Ids.newBuilder().addAllValues(api.findActiveGuardianStudentIds(request.value.uuid()).map { it.toString() }).build()
        }
    }
