package domain.notifications

import domain.shared.Repository
import java.time.Instant
import java.util.UUID

data class Notification(
    val id: UUID, val recipientId: UUID, val hikeId: UUID?, val type: String,
    val subject: String, val body: String, val sentAt: Instant?, val weatherWarning: String? = null,
)
interface NotificationRepository : Repository<Notification>
interface NotificationFactory {
    fun create(recipientId: UUID, hikeId: UUID?, type: String, subject: String, body: String, at: Instant, warning: String? = null): Notification
}
class NotificationFacade(private val notifications: NotificationRepository, private val factory: NotificationFactory)
