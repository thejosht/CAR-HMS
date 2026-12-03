package domain.hikemanagement

import domain.shared.LifecycleChange
import domain.shared.Repository
import domain.trailinformation.Trail
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

data class HikeDetails(
    val title: String, val description: String, val startsAt: LocalDateTime,
    val expectedDurationMinutes: Int, val registrationDeadline: LocalDateTime, val capacity: Int,
)
data class Hike(
    val id: UUID, val details: HikeDetails, val trailId: String, val trailName: String,
    val difficulty: String, val meetingPoint: String, val organizerId: UUID,
    val status: String, val signUpIds: List<UUID> = emptyList(),
    val history: List<LifecycleChange> = emptyList(),
)
data class SignUp(
    val id: UUID, val hikeId: UUID, val hikerId: UUID, val status: String,
    val registeredAt: Instant, val waitlistPosition: Int? = null,
)
interface HikeRepository : Repository<Hike>
interface SignUpRepository : Repository<SignUp>
interface HikeFactory { fun create(details: HikeDetails, trail: Trail, organizerId: UUID): Hike }
interface SignUpFactory {
    fun create(hikeId: UUID, hikerId: UUID, status: String, at: Instant, waitlistPosition: Int? = null): SignUp
}
class HikeFacade(
    private val hikes: HikeRepository,
    private val signUps: SignUpRepository,
    private val hikeFactory: HikeFactory,
    private val signUpFactory: SignUpFactory,
)
