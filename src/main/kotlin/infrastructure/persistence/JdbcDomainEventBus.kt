package infrastructure.persistence

import com.fasterxml.jackson.databind.ObjectMapper
import domain.shared.DomainEvent
import domain.shared.DomainEventBus
import org.springframework.context.ApplicationEventPublisher
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import java.util.UUID

class JdbcDomainEventBus(
    private val jdbc: NamedParameterJdbcTemplate,
    private val json: ObjectMapper,
    private val publisher: ApplicationEventPublisher,
) : DomainEventBus {
    override fun publish(event: DomainEvent) {
        jdbc.update(
            "INSERT INTO domain_events (id, name, aggregate_id, occurred_at, details) VALUES (:id, :name, :aggregateId, :at, :details)",
            mapOf("id" to UUID.randomUUID(), "name" to event.name, "aggregateId" to event.aggregateId,
                "at" to event.at.sqlTime(), "details" to json.json(event.details)),
        )
        publisher.publishEvent(event)
    }
}
