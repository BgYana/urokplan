package urokplan.client.assignments

import kotlinx.serialization.Serializable

@Serializable
data class AssignmentStudent(val studentPublicId: String, val studentDisplayName: String, val submissions: List<Submission>)
