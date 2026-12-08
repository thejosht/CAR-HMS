package application.usecases.implementation

import application.dtos.queries.BrowseHikeRequest
import application.dtos.queries.HikeSummary
import application.dtos.queries.RegistrationView
import application.services.Session
import application.services.SessionProvider
import application.usecases.BrowseHike
import domain.hikemanagement.*
import domain.hikermanagement.*
import domain.shared.RejectionKind
import domain.shared.RequestRejected
import domain.trailinformation.Difficulty
import java.time.Clock
import java.time.LocalDateTime
import java.util.UUID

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
        val caller = sessions.current()
        if (request.hikerId != null && caller?.hikerId != request.hikerId) {
            throw RequestRejected("the hiker ID does not match the authenticated caller", RejectionKind.FORBIDDEN)
        }
        val hiker = request.hikerId?.let(hikers::findHiker)
        val now = LocalDateTime.now(clock)
        val includeFull = request.includeFull && caller?.role in setOf("HIKER", "ORGANIZER") && hiker != null
        return hikes.openHikes(request.trailName, request.date, request.difficulty, now, includeFull)
            .map { summary(it, caller, hiker, now) }
    }

    fun managedHikes(): List<HikeSummary> {
        val caller = signedIn()
        val organizerId = when (caller.role) {
            "ADMIN" -> null
            "ORGANIZER" -> requireHikerId(caller)
            else -> throw RequestRejected("an approved organizer is required", RejectionKind.FORBIDDEN)
        }
        val hiker = caller.hikerId?.let(hikers::findHiker)
        val now = LocalDateTime.now(clock)
        return hikes.managedHikes(organizerId).map { summary(it, caller, hiker, now) }
    }

    fun createdHike(id: UUID): HikeSummary {
        val caller = signedIn()
        val hike = hikes.requireHike(id)
        if (caller.role != "ORGANIZER" || caller.hikerId != hike.organizerId) {
            throw RequestRejected("the hike belongs to another organizer", RejectionKind.FORBIDDEN)
        }
        return summary(hike, caller, caller.hikerId?.let(hikers::findHiker), LocalDateTime.now(clock))
    }

    fun myRegistrations(): List<RegistrationView> {
        val hikerId = requireHikerId(signedIn())
        val now = LocalDateTime.now(clock)
        return hikes.registrationsForHiker(hikerId).map { registrationView(it, now) }
            .sortedWith(compareBy<RegistrationView> { it.startsAt }.thenBy { it.registrationId })
    }

    fun registration(id: UUID): RegistrationView {
        val hikerId = requireHikerId(signedIn())
        val registration = hikes.requireRegistration(id)
        if (registration.hikerId != hikerId) throw RequestRejected("the registration belongs to another hiker", RejectionKind.FORBIDDEN)
        return registrationView(registration, LocalDateTime.now(clock))
    }

    private fun summary(hike: Hike, caller: Session?, hiker: Hiker?, now: LocalDateTime): HikeSummary {
        val registrations = hikes.registrations(hike.id)
        val matches = hiker?.let { Difficulty.valueOf(hike.difficulty).ordinal <= SkillLevel.valueOf(it.profile.skillLevel).ordinal + 1 }
        val canRegister = hiker != null && caller?.role in setOf("HIKER", "ORGANIZER") &&
            matches == true && hikers.findMembership(hiker.id)?.status == "ACTIVE" &&
            hike.status in setOf("OPEN", "FULL") && now.isBefore(hike.details.registrationDeadline) &&
            registrations.none { it.hikerId == hiker.id && it.status != "CANCELLED" }
        val canCancel = (caller?.role == "ADMIN" || (caller?.role == "ORGANIZER" && caller.hikerId == hike.organizerId)) &&
            hike.status !in setOf("CANCELLED", "FINISHED") && now.isBefore(hike.details.startsAt)
        return HikeSummary(
            hike.id, hike.details.title, hike.details.description, hike.trailId, hike.trailName, hike.difficulty,
            hike.details.startsAt, hike.details.expectedDurationMinutes, hike.details.registrationDeadline,
            hike.details.capacity, hike.organizerId, hikers.findHiker(hike.organizerId)?.profile?.name ?: "Organizer unavailable",
            (hike.details.capacity - registrations.count { it.status == "CONFIRMED" }).coerceAtLeast(0),
            matches, hike.meetingPoint, hike.status, canRegister, canCancel,
        )
    }

    private fun registrationView(registration: SignUp, now: LocalDateTime): RegistrationView {
        val hike = hikes.requireHike(registration.hikeId)
        return RegistrationView(
            registration.id, hike.id, hike.details.title, hike.trailName,
            hike.meetingPoint, hike.details.startsAt, hike.details.registrationDeadline,
            hike.status, registration.status, registration.registeredAt, registration.waitlistPosition,
            registration.status != "CANCELLED" && hike.status in setOf("OPEN", "FULL") && now.isBefore(hike.details.registrationDeadline),
        )
    }

    private fun signedIn() = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)

    private fun requireHikerId(caller: Session): UUID =
        caller.hikerId?.takeIf { caller.role in setOf("HIKER", "ORGANIZER") }
            ?: throw RequestRejected("a hiker account is required", RejectionKind.FORBIDDEN)
}
