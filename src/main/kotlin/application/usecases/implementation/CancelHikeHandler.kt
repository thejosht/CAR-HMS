package application.usecases.implementation

import application.dtos.queries.CancelHikeRequest
import application.services.SessionProvider
import application.usecases.CancelHike
import domain.hikemanagement.HikeFacade
import domain.shared.DomainEventBus
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import java.time.Clock

class CancelHikeHandler(
    private val hikes: HikeFacade,
    private val sessions: SessionProvider,
    private val clock: Clock,
    private val events: DomainEventBus,
    private val messages: HikeNotifications,
) : CancelHike {
    override fun cancelHike(request: CancelHikeRequest) {
        val caller = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)
        if (caller.userId != request.actorId) throw RequestRejected("the caller ID does not match the authenticated session", RejectionKind.FORBIDDEN)
        val hike = hikes.requireHike(request.hikeId)
        if (caller.role != "ADMIN" && !(caller.role == "ORGANIZER" && caller.hikerId == hike.organizerId)) {
            throw RequestRejected("the caller cannot cancel this hike", RejectionKind.FORBIDDEN)
        }
        val at = clock.instant()
        val change = hikes.prepareCancellation(hike.id, request.reason, caller.userId, caller.role, at.atZone(clock.zone).toLocalDateTime(), at)
        hikes.save(change)
        change.events.forEach(events::publish)
        change.registrations.forEach { registration ->
            messages.send(registration.hikerId, hike, "CANCELLATION", "${hike.details.title} has been cancelled",
                "${hike.details.title} has been cancelled. Reason: ${request.reason}")
        }
    }
}
