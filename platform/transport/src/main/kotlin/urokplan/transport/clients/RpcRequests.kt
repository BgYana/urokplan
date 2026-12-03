package urokplan.transport.clients

import urokplan.rpc.Id
import urokplan.rpc.Pair

internal fun id(value: Any): Id = Id.newBuilder().setValue(value.toString()).build()

internal fun pair(
    first: Any,
    second: Any,
): Pair =
    Pair
        .newBuilder()
        .setFirst(first.toString())
        .setSecond(second.toString())
        .build()
