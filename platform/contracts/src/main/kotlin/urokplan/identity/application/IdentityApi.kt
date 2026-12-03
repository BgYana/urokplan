package urokplan.identity.application

import java.util.UUID

interface IdentityApi {
    fun findAccountByPublicId(publicId: String): AccountReference?

    fun findAccountsByIds(ids: Set<UUID>): Map<UUID, AccountReference>
}
