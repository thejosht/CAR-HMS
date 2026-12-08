package application.usecases.implementation

import application.dtos.queries.CancelSignUpRequest
import application.dtos.queries.SignUpForHikeRequest
import application.services.SessionProvider
import application.usecases.CancelSignUp
import application.usecases.SignUpForHike
import domain.hikemanagement.HikeFacade
import domain.hikermanagement.HikerFacade
import domain.shared.DomainEventBus
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import domain.trailinformation.Difficulty
import java.time.Clock
import java.util.UUID

class HikeRegistrationHandler(
    private val hikes: HikeFacade,
    private val hikers: HikerFacade,
    private val sessions: SessionProvider,
    private val clock: Clock,
    private val events: DomainEventBus,
    private val messages: HikeNotifications,
) : SignUpForHike, CancelSignUp {
    private fun checkCaller(hikerId: UUID) {
        val caller = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)
        val hiker = hikers.requireHiker(hikerId)
        if (caller.hikerId != hikerId || caller.userId != hiker.accountId) {
            throw RequestRejected("the hiker ID does not match the authenticated caller", RejectionKind.FORBIDDEN)
        }
    }

    override fun signUpForHike(request: SignUpForHikeRequest): UUID {
        checkCaller(request.hikerId)
        if (hikers.requireMembership(request.hikerId).status != "ACTIVE") throw RequestRejected("the membership is not active", RejectionKind.CONFLICT)
        val hike = hikes.requireHike(request.hikeId)
        val at = clock.instant()
        val now = at.atZone(clock.zone).toLocalDateTime()
        hike.checkRegistrationWindow(now)
        hikers.checkHikeDifficulty(request.hikerId, Difficulty.valueOf(hike.difficulty).ordinal)
        val change = hikes.prepareSignUp(hike.id, request.hikerId, now, at)
        hikes.save(change)
        change.events.forEach(events::publish)
        val registration = change.registrations.single()
        if (registration.status == "WAITLISTED") {
            messages.send(request.hikerId, hike, "WAITLIST_CONFIRMATION", "Waiting list for ${hike.details.title}",
                "You are number ${registration.waitlistPosition} on the waiting list for ${hike.details.title}.")
        } else {
            messages.send(request.hikerId, hike, "SIGNUP_CONFIRMATION", "Your place on ${hike.details.title}",
                "Your place on ${hike.details.title} is confirmed.")
        }
        return registration.id
    }

    override fun cancelSignUp(request: CancelSignUpRequest) {
        checkCaller(request.hikerId)
        val at = clock.instant()
        val change = hikes.prepareRegistrationCancellation(request.registrationId, request.hikerId, at.atZone(clock.zone).toLocalDateTime(), at)
        hikes.save(change)
        change.events.forEach(events::publish)
        change.events.filter { it.name == "SignUpPromotedFromWaitlist" }.forEach { event ->
            val promoted = change.registrations.single { it.id == event.aggregateId }
            messages.send(promoted.hikerId, change.hike, "PROMOTION", "A place is available on ${change.hike.details.title}",
                "Your place on ${change.hike.details.title} is now confirmed.")
        }
    }
}
