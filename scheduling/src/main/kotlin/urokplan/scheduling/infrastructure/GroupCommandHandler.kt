package urokplan.scheduling.infrastructure

import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.TransactionManager
import urokplan.courses.application.GroupScheduleConflictException
import urokplan.courses.application.GroupScheduleUpdater
import urokplan.database.TransactionRunner
import urokplan.rpc.GroupScheduleCommand
import urokplan.transport.mapping.uuid

internal object GroupCommandReceipts : Table("scheduling.group_command_receipts") {
    val operationId = uuid("operation_id")
    val payload = binary("payload")
    val outcome = text("outcome")
    override val primaryKey = PrimaryKey(operationId)
}

class GroupCommandHandler(
    private val transactions: TransactionRunner,
    private val updater: GroupScheduleUpdater,
) {
    fun apply(command: GroupScheduleCommand) {
        val id = command.operationId.uuid()
        val target = command.targetId.uuid()
        val student = command.studentId.uuid()
        require(command.kind in setOf("ADD", "REMOVE_GROUP", "REMOVE_COURSE") && command.priceMinor >= 0)
        val result =
            transactions.inTransaction {
                TransactionManager.current().exec("SELECT pg_advisory_xact_lock(hashtextextended('$id', 0))")
                val existing = GroupCommandReceipts.selectAll().where { GroupCommandReceipts.operationId eq id }.singleOrNull()
                if (existing != null) {
                    require(existing[GroupCommandReceipts.payload].contentEquals(command.toByteArray())) { "Operation payload changed" }
                    return@inTransaction existing[GroupCommandReceipts.outcome]
                }
                val outcome =
                    try {
                        when (command.kind) {
                            "ADD" -> updater.addStudentToFutureLessons(target, student, command.priceMinor)
                            "REMOVE_GROUP" -> updater.removeStudentFromFutureLessons(target, student)
                            "REMOVE_COURSE" -> updater.removeStudentFromCourseFutureGroupLessons(target, student)
                        }
                        "DONE"
                    } catch (_: GroupScheduleConflictException) {
                        "CONFLICT"
                    }
                GroupCommandReceipts.insert {
                    it[operationId] = id
                    it[payload] = command.toByteArray()
                    it[GroupCommandReceipts.outcome] = outcome
                }
                outcome
            }
        if (result == "CONFLICT") throw GroupScheduleConflictException()
    }
}
