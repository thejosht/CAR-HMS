package domain.hikemanagement

import domain.shared.LifecycleChange
import domain.shared.DomainEvent
import domain.shared.Repository
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import domain.trailinformation.Trail
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalDate
import java.util.UUID

data class HikeDetails(
    val title: String, val description: String, val startsAt: LocalDateTime,
    val expectedDurationMinutes: Int, val registrationDeadline: LocalDateTime, val capacity: Int,
) {
    fun validate(now: LocalDateTime) {
        if (title.isBlank() || description.isBlank() || capacity <= 0 || expectedDurationMinutes <= 0 ||
            !startsAt.isAfter(now) || !registrationDeadline.isAfter(now) ||
            !registrationDeadline.isBefore(startsAt) || registrationDeadline.isBefore(startsAt.minusWeeks(2))
        ) throw RequestRejected("the hike details are invalid")
    }
}

enum class HikeStatus { OPEN, FULL, CLOSED, CANCELLED, FINISHED }
enum class SignUpStatus { CONFIRMED, WAITLISTED, CANCELLED }
data class Hike(
    val id: UUID, val details: HikeDetails, val trailId: String, val trailName: String,
    val difficulty: String, val meetingPoint: String, val organizerId: UUID,
    val status: String, val signUpIds: List<UUID> = emptyList(),
    val history: List<LifecycleChange> = emptyList(),
) {
    fun checkRegistrationWindow(now: LocalDateTime, cancellation: Boolean = false) {
        if (status !in setOf("OPEN", "FULL")) {
            throw RequestRejected(if (cancellation) "the hike no longer accepts cancellations" else "the hike does not accept registrations", RejectionKind.CONFLICT)
        }
        if (!now.isBefore(details.registrationDeadline)) throw RequestRejected("the registration deadline has been reached", RejectionKind.CONFLICT)
    }

    fun changeStatus(updated: String, actorId: UUID, actorType: String, at: Instant): Hike =
        if (updated == status) this else copy(status = updated, history = history + LifecycleChange(updated, actorId, actorType, at))

    fun cancel(reason: String, actorId: UUID, actorType: String, now: LocalDateTime, at: Instant): Hike {
        if (reason.isBlank()) throw RequestRejected("the hike cannot be cancelled")
        if (status in setOf("CANCELLED", "FINISHED") || !now.isBefore(details.startsAt)) {
            throw RequestRejected("the hike cannot be cancelled", RejectionKind.CONFLICT)
        }
        return changeStatus("CANCELLED", actorId, actorType, at)
    }
}
data class SignUp(
    val id: UUID, val hikeId: UUID, val hikerId: UUID, val status: String,
    val registeredAt: Instant, val waitlistPosition: Int? = null,
) {
    fun cancel(): SignUp {
        if (status == "CANCELLED") throw RequestRejected("the registration is already cancelled", RejectionKind.CONFLICT)
        return copy(status = "CANCELLED", waitlistPosition = null)
    }

    fun confirmFromWaitlist(): SignUp {
        if (status != "WAITLISTED") throw RequestRejected("the registration is not on the waiting list", RejectionKind.CONFLICT)
        return copy(status = "CONFIRMED", waitlistPosition = null)
    }
}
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
) {
    data class Change(val hike: Hike, val registrations: List<SignUp>, val events: List<DomainEvent>)

    fun requireHike(id: UUID): Hike = hikes.findById(id) ?: throw RequestRejected("the hike does not exist", RejectionKind.NOT_FOUND)
    fun requireRegistration(id: UUID): SignUp = signUps.findById(id) ?: throw RequestRejected("the registration does not exist", RejectionKind.NOT_FOUND)
    fun registrations(hikeId: UUID): List<SignUp> = signUps.all().filter { it.hikeId == hikeId }
    fun confirmedCount(hikeId: UUID): Int = registrations(hikeId).count { it.status == "CONFIRMED" }

    fun prepareCreation(details: HikeDetails, trail: Trail, organizerId: UUID, now: LocalDateTime, at: Instant): Change {
        details.validate(now)
        trail.validateForHike(details.startsAt.toLocalDate())
        val hike = hikeFactory.create(details, trail, organizerId).copy(
            history = listOf(LifecycleChange("OPEN", organizerId, "ORGANIZER", at)),
        )
        return Change(hike, emptyList(), listOf(DomainEvent("HikeCreated", hike.id, at)))
    }

    fun prepareSignUp(hikeId: UUID, hikerId: UUID, now: LocalDateTime, at: Instant): Change {
        val hike = requireHike(hikeId)
        hike.checkRegistrationWindow(now)
        val existing = registrations(hikeId)
        if (existing.any { it.hikerId == hikerId && it.status in setOf("CONFIRMED", "WAITLISTED") }) {
            throw RequestRejected("the hiker is already registered", RejectionKind.CONFLICT)
        }
        val confirmed = existing.count { it.status == "CONFIRMED" }
        val waiting = hike.status == "FULL" || confirmed >= hike.details.capacity
        val position = if (waiting) existing.count { it.status == "WAITLISTED" } + 1 else null
        val registration = signUpFactory.create(hike.id, hikerId, if (waiting) "WAITLISTED" else "CONFIRMED", at, position)
        var updated = hike.copy(signUpIds = hike.signUpIds + registration.id)
        if (!waiting && confirmed + 1 == hike.details.capacity) updated = updated.changeStatus("FULL", hikerId, "HIKER", at)
        val hikeEvent = if (updated.status != hike.status) "HikeFull" else "HikeRegistrationAdded"
        return Change(updated, listOf(registration), listOf(
            DomainEvent("SignUpCreated", registration.id, at, mapOf("hikeId" to hike.id.toString(), "hikerId" to hikerId.toString())),
            DomainEvent(hikeEvent, hike.id, at),
        ))
    }

    fun prepareRegistrationCancellation(registrationId: UUID, hikerId: UUID, now: LocalDateTime, at: Instant): Change {
        val original = requireRegistration(registrationId)
        if (original.hikerId != hikerId) throw RequestRejected("the registration belongs to another hiker", RejectionKind.FORBIDDEN)
        val hike = requireHike(original.hikeId)
        hike.checkRegistrationWindow(now, cancellation = true)
        val updated = linkedMapOf(original.id to original.cancel())
        val emitted = mutableListOf(DomainEvent("SignUpCancelled", original.id, at))
        val waiting = registrations(hike.id).filter { it.status == "WAITLISTED" && it.id != original.id }
            .sortedWith(compareBy<SignUp> { it.waitlistPosition ?: Int.MAX_VALUE }.thenBy { it.registeredAt })
            .toMutableList()
        if (original.status == "CONFIRMED" && waiting.isNotEmpty()) {
            val promoted = waiting.removeAt(0).confirmFromWaitlist()
            updated[promoted.id] = promoted
            emitted.add(DomainEvent("SignUpPromotedFromWaitlist", promoted.id, at))
        }
        waiting.forEachIndexed { index, registration ->
            if (registration.waitlistPosition != index + 1) {
                updated[registration.id] = registration.copy(waitlistPosition = index + 1)
                emitted.add(DomainEvent("WaitlistPositionChanged", registration.id, at))
            }
        }
        val confirmed = registrations(hike.id).map { updated[it.id] ?: it }.count { it.status == "CONFIRMED" }
        val changedHike = if (hike.status == "FULL" && confirmed < hike.details.capacity) {
            emitted.add(DomainEvent("HikeReopened", hike.id, at))
            hike.changeStatus("OPEN", hikerId, "HIKER", at)
        } else hike
        return Change(changedHike, updated.values.toList(), emitted)
    }

    fun prepareCancellation(hikeId: UUID, reason: String, actorId: UUID, actorType: String, now: LocalDateTime, at: Instant): Change {
        val hike = requireHike(hikeId).cancel(reason, actorId, actorType, now, at)
        val cancelled = registrations(hikeId).filter { it.status in setOf("CONFIRMED", "WAITLISTED") }.map { it.cancel() }
        val emitted = listOf(DomainEvent("HikeCancelled", hike.id, at)) + cancelled.map { DomainEvent("SignUpCancelled", it.id, at) }
        return Change(hike, cancelled, emitted)
    }

    fun prepareClosure(hikeId: UUID, actorId: UUID, now: LocalDateTime, at: Instant): Change? {
        val hike = requireHike(hikeId)
        if (hike.status in setOf("CLOSED", "CANCELLED", "FINISHED")) return null
        if (now.isBefore(hike.details.registrationDeadline)) throw RequestRejected("the registration deadline has not been reached", RejectionKind.CONFLICT)
        val closed = hike.changeStatus("CLOSED", actorId, "SYSTEM_TASK", at)
        return Change(closed, emptyList(), listOf(DomainEvent("HikeClosed", hikeId, at)))
    }

    fun prepareFinish(hikeId: UUID, actorId: UUID, today: LocalDate, at: Instant): Change? {
        val hike = requireHike(hikeId)
        if (hike.status != "CLOSED" || !hike.details.startsAt.toLocalDate().isBefore(today)) return null
        val finished = hike.changeStatus("FINISHED", actorId, "SYSTEM_TASK", at)
        return Change(finished, emptyList(), listOf(DomainEvent("HikeFinished", hike.id, at)))
    }

    fun findClosedHikesBefore(today: LocalDate): List<Hike> = hikes.all()
        .filter { it.status == "CLOSED" && it.details.startsAt.toLocalDate().isBefore(today) }
        .sortedBy { it.id }

    fun findOpenOrFullWithDeadlineReached(now: LocalDateTime): List<Hike> = hikes.all()
        .filter { it.status in setOf("OPEN", "FULL") && !now.isBefore(it.details.registrationDeadline) }
        .sortedBy { it.id }

    fun findHikesOnDate(date: LocalDate): List<Hike> = hikes.all()
        .filter { it.details.startsAt.toLocalDate() == date }
        .sortedBy { it.id }

    fun save(change: Change) {
        change.registrations.forEach(signUps::save)
        hikes.save(change.hike)
    }

    fun registrationsForHiker(hikerId: UUID): List<SignUp> = signUps.all().filter { it.hikerId == hikerId }

    fun managedHikes(organizerId: UUID?): List<Hike> = hikes.all()
        .filter { organizerId == null || it.organizerId == organizerId }
        .sortedWith(compareBy<Hike> { it.details.startsAt }.thenBy { it.id })

    fun hikesOnTrail(trailId: String, from: LocalDate, to: LocalDate): List<Hike> = hikes.all()
        .filter { it.trailId == trailId && it.details.startsAt.toLocalDate() in from..to }

    fun openHikes(trailName: String?, date: LocalDate?, difficulty: String?, now: LocalDateTime, includeFull: Boolean = false): List<Hike> = hikes.all()
        .filter { (it.status == "OPEN" || (includeFull && it.status == "FULL")) && now.isBefore(it.details.registrationDeadline) && now.isBefore(it.details.startsAt) }
        .filter { trailName.isNullOrBlank() || it.trailName.contains(trailName, ignoreCase = true) }
        .filter { date == null || it.details.startsAt.toLocalDate() == date }
        .filter { difficulty == null || it.difficulty == difficulty }
        .sortedWith(compareBy<Hike> { it.details.startsAt }.thenBy { it.id })
}
