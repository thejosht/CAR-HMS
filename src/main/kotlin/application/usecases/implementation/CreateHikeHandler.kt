package application.usecases.implementation

import application.dtos.queries.CreateHikeRequest
import application.services.ExternalServiceUnavailable
import application.services.NccTrailService
import application.services.SessionProvider
import application.usecases.CreateHike
import domain.hikemanagement.HikeDetails
import domain.hikemanagement.HikeFacade
import domain.hikermanagement.HikerFacade
import domain.shared.DomainEventBus
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import domain.trailinformation.Difficulty
import domain.trailinformation.TrailFacade
import java.time.Clock
import java.util.UUID

class CreateHikeHandler(
    private val hikes: HikeFacade,
    private val hikers: HikerFacade,
    private val trails: TrailFacade,
    private val ncc: NccTrailService,
    private val sessions: SessionProvider,
    private val clock: Clock,
    private val events: DomainEventBus,
) : CreateHike {
    override fun createHike(request: CreateHikeRequest): UUID {
        val caller = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)
        if (caller.role !in setOf("ORGANIZER", "ADMIN") || caller.hikerId != request.organizerId) {
            throw RequestRejected("an approved organizer is required", RejectionKind.FORBIDDEN)
        }
        val organizer = hikers.requireHiker(request.organizerId)
        if (caller.userId != organizer.accountId) throw RequestRejected("the organizer ID does not match the authenticated caller", RejectionKind.FORBIDDEN)
        val at = clock.instant()
        val now = at.atZone(clock.zone).toLocalDateTime()
        val details = HikeDetails(request.title, request.description, request.startsAt, request.expectedDurationMinutes, request.registrationDeadline, request.capacity)
        details.validate(now)
        if (request.trailId.isBlank()) throw RequestRejected("the hike details are invalid")
        val trail = try {
            ncc.findTrail(request.trailId, request.startsAt.toLocalDate())
        } catch (_: ExternalServiceUnavailable) {
            trails.cachedTrail(request.trailId) ?: throw RequestRejected("the trail information is unavailable", RejectionKind.SERVICE_UNAVAILABLE)
        } ?: throw RequestRejected("the trail information is unavailable", RejectionKind.NOT_FOUND)
        if (trail.id != request.trailId) throw RequestRejected("the trail information is invalid")
        trail.validateForHike(request.startsAt.toLocalDate())
        hikers.checkOrganizerCertification(organizer.id, request.startsAt.toLocalDate(), Difficulty.valueOf(trail.difficulty).ordinal)
        val change = hikes.prepareCreation(details, trail, organizer.id, now, at)
        trails.cache(trail)
        hikes.save(change)
        change.events.forEach(events::publish)
        return change.hike.id
    }
}
