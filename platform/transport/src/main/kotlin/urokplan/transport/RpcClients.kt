package urokplan.transport

import io.grpc.ManagedChannel
import io.grpc.ManagedChannelBuilder
import urokplan.courses.application.CoursesApi
import urokplan.identity.application.IdentityApi
import urokplan.identity.application.IdentityAuthentication
import urokplan.relationships.application.RelationshipsApi
import urokplan.scheduling.application.SchedulingApi
import urokplan.transport.clients.CoursesRpcClient
import urokplan.transport.clients.IdentityAuthenticationRpcClient
import urokplan.transport.clients.IdentityRpcClient
import urokplan.transport.clients.RelationshipsRpcClient
import urokplan.transport.clients.RpcScheduleReferenceReader
import urokplan.transport.clients.SchedulingRpcClient
import java.util.concurrent.TimeUnit

class RpcClients(
    private val addresses: Map<String, String> = emptyMap(),
) : AutoCloseable {
    private val channels = mutableMapOf<String, ManagedChannel>()

    val scheduleReferences by lazy {
        RpcScheduleReferenceReader(this, (System.getenv("SCHEDULE_COURSE_CONCURRENCY") ?: "4").toInt())
    }

    @Synchronized
    fun channel(service: String): ManagedChannel =
        channels.getOrPut(service) {
            val address = addresses[service] ?: System.getenv("${service.uppercase()}_GRPC_ADDRESS") ?: "$service:9090"
            ManagedChannelBuilder.forTarget(address).usePlaintext().build()
        }

    val identity: IdentityApi by lazy { IdentityRpcClient { channel("identity") } }

    val authentication: IdentityAuthentication by lazy { IdentityAuthenticationRpcClient { channel("identity") } }

    val relationships: RelationshipsApi by lazy { RelationshipsRpcClient { channel("relationships") } }

    val courses: CoursesApi by lazy { CoursesRpcClient { channel("courses") } }

    val scheduling: SchedulingApi by lazy { SchedulingRpcClient { channel("scheduling") } }

    override fun close() {
        channels.values.forEach { it.shutdown() }
        channels.values.forEach { if (!it.awaitTermination(2, TimeUnit.SECONDS)) it.shutdownNow() }
    }
}
