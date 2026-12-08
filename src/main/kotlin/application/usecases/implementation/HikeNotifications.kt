package application.usecases.implementation

import application.services.EmailService
import application.services.ExternalServiceUnavailable
import domain.hikemanagement.Hike
import domain.notifications.Notification
import domain.notifications.NotificationFacade
import domain.shared.DomainEvent
import domain.shared.DomainEventBus
import java.time.Clock
import java.time.Instant
import java.util.UUID

class HikeNotifications(
    private val notifications: NotificationFacade,
    private val email: EmailService,
    private val events: DomainEventBus,
    private val clock: Clock,
) {
    fun send(recipientId: UUID, hike: Hike, type: String, subject: String, body: String, warning: String? = null, at: Instant = clock.instant()): Notification {
        val notification = notifications.prepare(recipientId, hike.id, type, subject, body, at, warning)
        try {
            email.send(notification)
        } catch (_: ExternalServiceUnavailable) {
            val pending = notifications.recordPending(notification)
            events.publish(DomainEvent("NotificationQueued", pending.id, at, mapOf("type" to type, "recipientId" to recipientId.toString())))
            return pending
        }
        return markSent(notification, at)
    }

    fun retry(notification: Notification, at: Instant): Boolean {
        try {
            email.send(notification)
        } catch (_: ExternalServiceUnavailable) {
            return false
        }
        markSent(notification, at)
        return true
    }

    fun discard(notification: Notification, at: Instant) {
        notifications.discard(notification)
        events.publish(DomainEvent("NotificationDiscarded", notification.id, at))
    }

    private fun markSent(notification: Notification, at: Instant): Notification {
        val sent = notifications.recordSent(notification, at)
        events.publish(DomainEvent("NotificationSent", sent.id, at, mapOf("type" to sent.type, "recipientId" to sent.recipientId.toString())))
        return sent
    }
}
