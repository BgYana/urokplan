package urokplan.transport

class DependencyException(
    val code: String,
    val timedOut: Boolean = false,
    cause: Throwable? = null,
) : RuntimeException(code, cause)
