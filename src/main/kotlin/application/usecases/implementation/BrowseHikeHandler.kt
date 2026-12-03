package application.usecases.implementation

import application.dtos.queries.BrowseHikeRequest
import application.dtos.queries.HikeSummary
import application.services.SessionProvider
import application.usecases.BrowseHike
import domain.hikemanagement.HikeFacade
import domain.hikermanagement.HikerFacade
import domain.hikermanagement.SkillLevel
import domain.shared.RequestRejected
import domain.trailinformation.Difficulty
import java.time.Clock
import java.time.LocalDateTime

class BrowseHikeHandler(
    private val hikes: HikeFacade,
    private val hikers: HikerFacade,
    private val sessions: SessionProvider,
    private val clock: Clock,
) : BrowseHike {
    override fun browseHike(request: BrowseHikeRequest): List<HikeSummary> {
        if (request.difficulty != null && Difficulty.entries.none { it.name == request.difficulty }) {
            throw RequestRejected("the difficulty is invalid")
        }
        if (request.hikerId != null && sessions.current()?.hikerId != request.hikerId) {
            throw RequestRejected("the hiker ID does not match the authenticated caller")
        }
        val hiker = request.hikerId?.let(hikers::findHiker)
        return hikes.openHikes(request.trailName, request.date, request.difficulty, LocalDateTime.now(clock)).map { hike ->
            HikeSummary(
                hike.id, hike.details.title, hike.details.description, hike.trailId, hike.trailName, hike.difficulty,
                hike.details.startsAt, hike.details.expectedDurationMinutes, hike.details.registrationDeadline,
                hike.details.capacity, hike.organizerId, hikers.findHiker(hike.organizerId)?.profile?.name ?: "Organizer unavailable",
                (hike.details.capacity - hikes.confirmedCount(hike.id)).coerceAtLeast(0),
                hiker?.let { Difficulty.valueOf(hike.difficulty).ordinal <= SkillLevel.valueOf(it.profile.skillLevel).ordinal + 1 },
            )
        }
    }
}
