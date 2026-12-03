package application.usecases.implementation

import application.dtos.queries.CloseHikeRequest
import application.dtos.queries.SendHikeReminderRequest
import application.services.ExternalServiceUnavailable
import application.services.SessionProvider
import application.services.WeatherService
import application.usecases.CloseHike
import application.usecases.SendHikeReminder
import domain.hikemanagement.HikeFacade
import domain.notifications.NotificationFacade
import domain.shared.DomainEventBus
import domain.shared.RequestRejected
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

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
        ?: throw RequestRejected("an authorized scheduled system task is required")

    override fun closeHike(request: CloseHikeRequest) {
        val caller = authorizedTask()
        val change = hikes.prepareClosure(request.hikeId, caller.userId, LocalDateTime.now(clock.withZone(ottawa)), clock.instant()) ?: return
        hikes.save(change)
        change.events.forEach(events::publish)
    }

    override fun sendHikeReminder(request: SendHikeReminderRequest) {
        authorizedTask()
        val hike = hikes.requireHike(request.hikeId)
        if (hike.status in setOf("CANCELLED", "FINISHED")) return
        val date = hike.details.startsAt.toLocalDate()
        if (LocalDate.now(clock.withZone(ottawa)) != date.minusDays(1)) {
            throw RequestRejected("reminders are sent the day before the hike")
        }
        val recipients = hikes.registrations(hike.id).filter { it.status == "CONFIRMED" }
            .map { it.hikerId }.distinct().filterNot { notifications.hasReminder(hike.id, it) }
        if (recipients.isEmpty()) return
        val forecast = try { weather.forecast(hike.trailId, date) } catch (_: ExternalServiceUnavailable) { null }
        val warning = forecast?.let { text ->
            listOf("rain", "snow").filter { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) }
                .takeIf { it.isNotEmpty() }?.joinToString(" and ")
        }
        val body = "${hike.details.title}: $date at ${hike.details.startsAt.toLocalTime()}. Trail: ${hike.trailName}. Meeting point: ${hike.meetingPoint}." +
            (warning?.let { " Weather warning: $it expected." } ?: "")
        recipients.forEach { messages.send(it, hike, "HIKE_REMINDER", "Reminder: ${hike.details.title}", body, warning) }
    }
}
