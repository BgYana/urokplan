package urokplan.transport.clients

import io.grpc.Channel
import urokplan.identity.application.AccountReference
import urokplan.identity.application.IdentityApi
import urokplan.rpc.IdentityRpcGrpc
import urokplan.rpc.Ids
import urokplan.transport.mapping.model
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class IdentityRpcClient(
    private val channel: () -> Channel,
) : IdentityApi {
    override fun findAccountByPublicId(publicId: String): AccountReference? =
        readRpc { remaining ->
            IdentityRpcGrpc
                .newBlockingStub(channel())
                .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)
                .findAccount(id(publicId))
                .let { if (it.hasAccount()) it.account.model() else null }
        }

    override fun findAccountsByIds(ids: Set<UUID>): Map<UUID, AccountReference> {
        if (ids.isEmpty()) return emptyMap()
        return readRpc { remaining ->
            IdentityRpcGrpc
                .newBlockingStub(channel())
                .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)
                .findAccounts(Ids.newBuilder().addAllValues(ids.map { it.toString() }).build())
                .accountsList
                .map { it.model() }
                .associateBy { it.id }
        }
    }
}
