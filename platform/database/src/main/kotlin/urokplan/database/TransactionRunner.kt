package urokplan.database

interface TransactionRunner {
    fun <T> inTransaction(block: () -> T): T
}
