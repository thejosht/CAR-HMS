package domain.notifications

import domain.shared.Repository
import java.time.Instant
import java.util.UUID

data class Notification(
    val id: UUID, val recipientId: UUID, val hikeId: UUID?, val type: String,
    val subject: String, val body: String, val sentAt: Instant?, val weatherWarning: String? = null,
    val status: String = "PENDING", val createdAt: Instant? = null,
)
interface NotificationRepository : Repository<Notification>
interface NotificationFactory {
    fun create(recipientId: UUID, hikeId: UUID?, type: String, subject: String, body: String, at: Instant, warning: String? = null): Notification
}
class NotificationFacade(private val notifications: NotificationRepository, private val factory: NotificationFactory) {
    fun hasReminder(hikeId: UUID, recipientId: UUID): Boolean = notifications.all().any {
        it.hikeId == hikeId && it.recipientId == recipientId && it.type == "HIKE_REMINDER" && it.status in setOf("SENT", "PENDING")
    }

    fun pending(now: Instant): List<Notification> = notifications.all()
        .filter { it.status == "PENDING" && (it.createdAt == null || !it.createdAt.isAfter(now)) }
        .sortedWith(compareBy<Notification> { it.createdAt }.thenBy { it.id })

    fun discard(notification: Notification): Notification =
        notification.copy(status = "DISCARDED", sentAt = null).also(notifications::save)

    fun prepare(recipientId: UUID, hikeId: UUID?, type: String, subject: String, body: String, at: Instant, warning: String? = null): Notification =
        factory.create(recipientId, hikeId, type, subject, body, at, warning)

    fun recordSent(notification: Notification, at: Instant): Notification =
        notification.copy(sentAt = at, status = "SENT").also(notifications::save)

    fun recordPending(notification: Notification): Notification =
        notification.copy(sentAt = null, status = "PENDING").also(notifications::save)
}
