package urokplan.transport.mapping

import urokplan.identity.application.AccountReference
import urokplan.identity.domain.AccountRole
import urokplan.rpc.AccountMessage

fun AccountReference.wire(): AccountMessage =
    AccountMessage
        .newBuilder()
        .setId(id.toString())
        .setPublicId(publicId)
        .setDisplayName(displayName)
        .addAllRoles(roles.map { it.name })
        .setBillingTimeZone(billingTimeZone)
        .build()

fun AccountMessage.model(): AccountReference =
    AccountReference(
        id.uuid(),
        publicId,
        displayName,
        rolesList.map { AccountRole.valueOf(it) }.toSet(),
        billingTimeZone,
    )
