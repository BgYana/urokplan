package urokplan.database

import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.transactions.TransactionManager

class DatabaseHandle internal constructor(
    private val dataSource: HikariDataSource,
    val database: Database,
) : TransactionRunner,
    AutoCloseable {
    fun isReady(): Boolean =
        runCatching {
            dataSource.connection.use { connection ->
                connection.prepareStatement("SELECT 1").use { statement ->
                    statement.executeQuery().use { result -> result.next() && result.getInt(1) == 1 }
                }
            }
        }.getOrDefault(false)

    fun <T> transaction(block: org.jetbrains.exposed.sql.Transaction.() -> T): T =
        org.jetbrains.exposed.sql.transactions
            .transaction(database, statement = block)

    override fun <T> inTransaction(block: () -> T): T =
        org.jetbrains.exposed.sql.transactions
            .transaction(database) { block() }

    override fun close() {
        TransactionManager.closeAndUnregister(database)
        dataSource.close()
    }
}
