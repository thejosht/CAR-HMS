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
