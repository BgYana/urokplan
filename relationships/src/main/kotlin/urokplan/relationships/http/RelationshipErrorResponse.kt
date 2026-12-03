package urokplan.relationships.http

import kotlinx.serialization.Serializable

@Serializable
data class RelationshipErrorResponse(
    val code: String,
)
