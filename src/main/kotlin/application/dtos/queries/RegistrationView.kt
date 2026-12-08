package application.dtos.queries

import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

data class RegistrationView(
    val registrationId: UUID, val hikeId: UUID, val hikeTitle: String, val trailName: String,
    val meetingPoint: String, val startsAt: LocalDateTime, val registrationDeadline: LocalDateTime,
    val hikeStatus: String, val status: String, val registeredAt: Instant,
    val waitlistPosition: Int?, val canCancel: Boolean,
)
