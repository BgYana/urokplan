package urokplan.transport.servers

import io.grpc.stub.StreamObserver
import urokplan.courses.application.CoursesApi
import urokplan.rpc.CourseResult
import urokplan.rpc.CoursesRpcGrpc
import urokplan.rpc.EnrollmentResult
import urokplan.rpc.EnrollmentsResult
import urokplan.rpc.GroupResult
import urokplan.rpc.Id
import urokplan.rpc.Pair
import urokplan.transport.mapping.uuid
import urokplan.transport.mapping.wire

fun coursesRpc(api: CoursesApi) =
    object : CoursesRpcGrpc.CoursesRpcImplBase() {
        override fun findCourse(
            request: Id,
            observer: StreamObserver<CourseResult>,
        ) = reply(observer) {
            CourseResult.newBuilder().apply { api.findCourse(request.value.uuid())?.let { setCourse(it.wire()) } }.build()
        }

        override fun findEnrollment(
            request: Pair,
            observer: StreamObserver<EnrollmentResult>,
        ) = reply(observer) {
            EnrollmentResult.newBuilder().apply { api.findEnrollment(request.first.uuid(), request.second.uuid())?.let { setEnrollment(it.wire()) } }.build()
        }

        override fun findActiveEnrollment(
            request: Pair,
            observer: StreamObserver<EnrollmentResult>,
        ) = reply(observer) {
            EnrollmentResult.newBuilder().apply { api.findActiveEnrollment(request.first.uuid(), request.second.uuid())?.let { setEnrollment(it.wire()) } }.build()
        }

        override fun activeEnrollments(
            request: Id,
            observer: StreamObserver<EnrollmentsResult>,
        ) = reply(observer) {
            EnrollmentsResult.newBuilder().addAllEnrollments(api.findActiveEnrollments(request.value.uuid()).map { it.wire() }).build()
        }

        override fun findGroup(
            request: Id,
            observer: StreamObserver<GroupResult>,
        ) = reply(observer) {
            GroupResult.newBuilder().apply { api.findGroup(request.value.uuid())?.let { setGroup(it.wire()) } }.build()
        }
    }
