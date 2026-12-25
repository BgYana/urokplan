package urokplan.transport.servers

import io.grpc.stub.StreamObserver
import urokplan.identity.application.AccountReference
import urokplan.identity.application.IdentityApi
import urokplan.identity.application.IdentityAuthentication
import urokplan.rpc.AccountResult
import urokplan.rpc.AccountsResult
import urokplan.rpc.Id
import urokplan.rpc.IdentityRpcGrpc
import urokplan.rpc.Ids
import urokplan.rpc.SessionResult
import urokplan.transport.mapping.uuid
import urokplan.transport.mapping.wire

fun identityRpc(
    api: IdentityApi,
    authentication: IdentityAuthentication,
) = object : IdentityRpcGrpc.IdentityRpcImplBase() {
    override fun findAccount(
        request: Id,
        observer: StreamObserver<AccountResult>,
    ) = reply(observer) {
        AccountResult.newBuilder().apply { api.findAccountByPublicId(request.value)?.let { setAccount(it.wire()) } }.build()
    }

    override fun findAccounts(
        request: Ids,
        observer: StreamObserver<AccountsResult>,
    ) = reply(observer) {
        AccountsResult.newBuilder().addAllAccounts(api.findAccountsByIds(request.valuesList.map { it.uuid() }.toSet()).values.map { it.wire() }).build()
    }

    override fun resolveSession(
        request: Id,
        observer: StreamObserver<SessionResult>,
    ) = reply(observer) {
        SessionResult
            .newBuilder()
            .apply {
                authentication.resolveSession(request.value)?.let { session ->
                    setSessionId(session.sessionId.toString())
                    val account = session.account
                    setAccount(AccountReference(account.id, account.publicId, account.displayName, account.roles, account.billingTimeZone).wire())
                }
            }.build()
    }
}
