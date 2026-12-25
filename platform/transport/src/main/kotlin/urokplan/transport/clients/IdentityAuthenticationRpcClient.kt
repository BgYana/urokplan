package urokplan.transport.clients

import io.grpc.Channel
import urokplan.identity.application.AuthenticatedSession
import urokplan.identity.application.IdentityAuthentication
import urokplan.identity.domain.Account
import urokplan.rpc.IdentityRpcGrpc
import urokplan.transport.mapping.model
import urokplan.transport.mapping.uuid
import java.time.Instant
import java.util.concurrent.TimeUnit

internal class IdentityAuthenticationRpcClient(
    private val channel: () -> Channel,
) : IdentityAuthentication {
    override fun resolveSession(token: String): AuthenticatedSession? =
        readRpc { remaining ->
            val result =
                IdentityRpcGrpc
                    .newBlockingStub(channel())
                    .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)
                    .resolveSession(id(token))
            if (!result.hasAccount()) {
                null
            } else {
                val account = result.account.model()
                AuthenticatedSession(
                    result.sessionId.uuid(),
                    Account(account.id, account.publicId, "", account.displayName, account.roles, Instant.EPOCH, account.billingTimeZone),
                )
            }
        }
}
