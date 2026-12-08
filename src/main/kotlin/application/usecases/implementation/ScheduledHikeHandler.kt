package application.usecases.implementation

import application.dtos.queries.CloseHikeRequest
import application.dtos.queries.SendHikeReminderRequest
import application.services.ExternalServiceUnavailable
import application.services.SessionProvider
import application.services.WeatherService
import application.usecases.CloseHike
import application.usecases.SendHikeReminder
import domain.hikemanagement.HikeFacade
import domain.notifications.Notification
import domain.notifications.NotificationFacade
import domain.shared.DomainEventBus
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

data class CloseSummary(val closedHikeIds: List<UUID>)
data class ReminderSummary(val sent: Int, val queued: Int)

class ScheduledHikeHandler(
    private val hikes: HikeFacade,
    private val notifications: NotificationFacade,
    private val sessions: SessionProvider,
    private val clock: Clock,
    private val weather: WeatherService,
    private val events: DomainEventBus,
    private val messages: HikeNotifications,
) : CloseHike, SendHikeReminder {
    private val ottawa = ZoneId.of("America/Toronto")

    private fun authorizedTask() = sessions.current()?.takeIf { it.role == "SYSTEM_TASK" }
        ?: throw RequestRejected("an authorized scheduled system task is required", RejectionKind.FORBIDDEN)

    override fun closeHike(request: CloseHikeRequest) {
        closeHikeAt(request, clock.instant())
    }

    private fun closeHikeAt(request: CloseHikeRequest, now: Instant): Boolean {
        val caller = authorizedTask()
        val change = hikes.prepareClosure(request.hikeId, caller.userId, now.atZone(ottawa).toLocalDateTime(), now) ?: return false
        hikes.save(change)
        change.events.forEach(events::publish)
        return true
    }

    fun closeExpiredHikes(now: Instant = clock.instant()): CloseSummary {
        authorizedTask()
        val candidates = hikes.findOpenOrFullWithDeadlineReached(now.atZone(ottawa).toLocalDateTime())
        val closed = candidates.filter { closeHikeAt(CloseHikeRequest(it.id), now) }.map { it.id }
        return CloseSummary(closed)
    }

    fun finishPastHikes(now: Instant = clock.instant()): List<UUID> {
        val caller = authorizedTask()
        val today = now.atZone(ottawa).toLocalDate()
        return hikes.findClosedHikesBefore(today).mapNotNull { hike ->
            val change = hikes.prepareFinish(hike.id, caller.userId, today, now) ?: return@mapNotNull null
            hikes.save(change)
            change.events.forEach(events::publish)
            hike.id
        }
    }

    fun retryPendingNotifications(now: Instant = clock.instant()): Int {
        authorizedTask()
        var sent = 0
        for (notification in notifications.pending(now).take(25)) {
            val eligible = eligibleNotification(notification, now)
            if (eligible == null) {
                messages.discard(notification, now)
            } else {
                // Stop this batch when SMTP is down instead of waiting on every message.
                if (!messages.retry(eligible, now)) break
                sent++
            }
        }
        return sent
    }

    private fun eligibleNotification(notification: Notification, now: Instant): Notification? {
        val hikeId = notification.hikeId ?: return null
        val hike = hikes.requireHike(hikeId)
        if (notification.type == "CANCELLATION") {
            return notification.takeIf { hike.status == "CANCELLED" }
        }
        if (hike.status in setOf("CANCELLED", "FINISHED") ||
            !now.atZone(ottawa).toLocalDateTime().isBefore(hike.details.startsAt)) return null

        val registration = hikes.registrations(hikeId).firstOrNull { it.hikerId == notification.recipientId && it.status != "CANCELLED" }
            ?: return null
        // Do not deliver a message from an earlier, cancelled registration.
        if (notification.createdAt != null && registration.registeredAt.isAfter(notification.createdAt)) return null
        return when (notification.type) {
            "HIKE_REMINDER", "PROMOTION", "SIGNUP_CONFIRMATION" -> notification.takeIf { registration.status == "CONFIRMED" }
            "WAITLIST_CONFIRMATION" -> notification.takeIf { registration.status == "WAITLISTED" }?.copy(
                body = "You are number ${registration.waitlistPosition} on the waiting list for ${hike.details.title}."
            )
            else -> null
        }
    }

    override fun sendHikeReminder(request: SendHikeReminderRequest) {
        sendReminderAt(request, clock.instant())
    }

    fun sendRemindersForTomorrow(now: Instant = clock.instant()): ReminderSummary {
        authorizedTask()
        val tomorrow = now.atZone(ottawa).toLocalDate().plusDays(1)
        val prepared = hikes.findHikesOnDate(tomorrow).flatMap { sendReminderAt(SendHikeReminderRequest(it.id), now) }
        return ReminderSummary(prepared.count { it.status == "SENT" }, prepared.count { it.status == "PENDING" })
    }

    private fun sendReminderAt(request: SendHikeReminderRequest, now: Instant): List<Notification> {
        authorizedTask()
        val hike = hikes.requireHike(request.hikeId)
        if (hike.status in setOf("CANCELLED", "FINISHED")) return emptyList()
        val date = hike.details.startsAt.toLocalDate()
        if (now.atZone(ottawa).toLocalDate() != date.minusDays(1)) {
            throw RequestRejected("reminders are sent the day before the hike")
        }
        val recipients = hikes.registrations(hike.id).filter { it.status == "CONFIRMED" }
            .map { it.hikerId }.distinct().filterNot { notifications.hasReminder(hike.id, it) }
        if (recipients.isEmpty()) return emptyList()
        val forecast = try { weather.forecast(hike.trailId, date) } catch (_: ExternalServiceUnavailable) { null }
        val warning = forecast?.let { text ->
            listOf("rain", "snow").filter { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) }
                .takeIf { it.isNotEmpty() }?.joinToString(" and ")
        }
        val body = "${hike.details.title}: $date at ${hike.details.startsAt.toLocalTime()}. Trail: ${hike.trailName}. Meeting point: ${hike.meetingPoint}." +
            (warning?.let { " Weather warning: $it expected." } ?: "")
        return recipients.map { messages.send(it, hike, "HIKE_REMINDER", "Reminder: ${hike.details.title}", body, warning, now) }
    }
}
