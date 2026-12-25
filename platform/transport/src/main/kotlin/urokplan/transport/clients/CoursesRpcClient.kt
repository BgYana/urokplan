package urokplan.transport.clients

import io.grpc.Channel
import urokplan.courses.application.CoursesApi
import urokplan.rpc.CoursesRpcGrpc
import urokplan.transport.mapping.model
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class CoursesRpcClient(
    private val channel: () -> Channel,
) : CoursesApi {
    private fun stub(remaining: Long) =
        CoursesRpcGrpc
            .newBlockingStub(channel())
            .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)

    override fun findCourse(id: UUID) = readRpc { stub(it).findCourse(id(id)).let { r -> if (r.hasCourse()) r.course.model() else null } }

    override fun findEnrollment(
        courseId: UUID,
        studentId: UUID,
    ) = readRpc {
        stub(it).findEnrollment(pair(courseId, studentId)).let { r -> if (r.hasEnrollment()) r.enrollment.model() else null }
    }

    override fun findActiveEnrollment(
        courseId: UUID,
        studentId: UUID,
    ) = readRpc {
        stub(it).findActiveEnrollment(pair(courseId, studentId)).let { r -> if (r.hasEnrollment()) r.enrollment.model() else null }
    }

    override fun findActiveEnrollments(courseId: UUID) =
        readRpc {
            stub(it).activeEnrollments(id(courseId)).enrollmentsList.map { r -> r.model() }
        }

    override fun findGroup(id: UUID) = readRpc { stub(it).findGroup(id(id)).let { r -> if (r.hasGroup()) r.group.model() else null } }
}
