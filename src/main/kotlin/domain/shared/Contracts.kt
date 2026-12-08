package domain.shared

import java.time.Instant
import java.util.UUID

interface Repository<T> {
    fun findById(id: UUID): T?
    fun all(): List<T>
    fun save(entity: T)
}

data class DomainEvent(val name: String, val aggregateId: UUID, val at: Instant, val details: Map<String, String> = emptyMap())
interface DomainEventBus { fun publish(event: DomainEvent) }
enum class RejectionKind { INVALID_REQUEST, UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, CONFLICT, SERVICE_UNAVAILABLE }
class RequestRejected(val reason: String, val kind: RejectionKind = RejectionKind.INVALID_REQUEST) : RuntimeException(reason)
data class LifecycleChange(val status: String, val sourceId: UUID, val sourceType: String, val at: Instant)
