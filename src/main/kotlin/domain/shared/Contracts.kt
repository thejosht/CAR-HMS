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
class RequestRejected(val reason: String) : RuntimeException(reason)
data class LifecycleChange(val status: String, val sourceId: UUID, val sourceType: String, val at: Instant)
