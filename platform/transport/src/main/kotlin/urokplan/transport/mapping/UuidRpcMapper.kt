package urokplan.transport.mapping

import java.util.UUID

fun String.uuid(): UUID = UUID.fromString(this)
