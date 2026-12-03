package urokplan.billing

import urokplan.billing.http.billingRoutes
import urokplan.billing.http.mockPaymentRoutes
import urokplan.billing.infrastructure.AttendanceConsumer
import urokplan.transport.ServiceRuntime
import java.time.Clock

fun main() {
    val runtime = ServiceRuntime("billing")
    try {
        val clock = Clock.systemUTC()
        val module =
            BillingModule.create(
                runtime.database,
                runtime.clients.identity,
                runtime.clients.relationships,
                runtime.clients.courses,
                runtime.clients.scheduling,
                clock,
            )
        val consumer = runtime.manage(AttendanceConsumer(runtime.database, clock))
        runtime.readyWhen(consumer::isHealthy)
        runtime.start {
            billingRoutes(module.useCases, runtime.clients.authentication)
            module.mockPayments?.let { mockPaymentRoutes(it) }
        }
        runtime.awaitShutdown()
    } catch (failure: Exception) {
        runtime.close()
        throw failure
    }
}
