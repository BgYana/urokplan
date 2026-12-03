package urokplan.transport

import org.slf4j.LoggerFactory
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class PollingWorker(
    name: String,
    work: () -> Unit,
) : AutoCloseable {
    private val executor = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, name) }

    init {
        executor.scheduleWithFixedDelay({
            try {
                work()
            } catch (failure: Exception) {
                LoggerFactory.getLogger(name).warn("Work deferred; will retry", failure)
            }
        }, 0, 1, TimeUnit.SECONDS)
    }

    override fun close() {
        executor.shutdown()
        if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
            executor.shutdownNow()
            check(executor.awaitTermination(5, TimeUnit.SECONDS)) { "Worker did not stop" }
        }
    }
}
