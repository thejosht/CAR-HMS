package application.dtos.queries

import java.time.LocalDate
import java.util.UUID

data class TrailView(
    val trailId: String, val name: String, val difficulty: String, val meetingPoint: String,
    val hikingPermitted: Boolean, val opensOn: LocalDate, val closesOn: LocalDate,
)

data class TrailUsageRequest(val trailId: String, val from: LocalDate, val to: LocalDate)

data class TrailUsageView(
    val reportId: UUID, val trailId: String, val trailName: String,
    val from: LocalDate, val to: LocalDate, val hikeCount: Int, val participantCount: Int, val cancelledHikeCount: Int,
)
