package infrastructure.persistence

import domain.notifications.*
import domain.trailinformation.*
import domain.trailusagereporting.*
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate

class JdbcTrailRepository(jdbc: NamedParameterJdbcTemplate) : TrailRepository {
    private val store = JdbcStore<String, Trail>(
        jdbc, "trails",
        RowMapper { rs, _ -> Trail(rs.getString("id"), rs.getString("name"), rs.getString("difficulty"),
            rs.getString("meeting_point"), rs.getBoolean("hiking_permitted"), rs.date("opens_on"), rs.date("closes_on"),
            rs.getObject("latitude", Double::class.javaObjectType), rs.getObject("longitude", Double::class.javaObjectType)) },
        { t -> mapOf(
            "id" to t.id, "name" to t.name, "difficulty" to t.difficulty, "meeting_point" to t.meetingPoint,
            "hiking_permitted" to t.hikingPermitted, "opens_on" to t.opensOn, "closes_on" to t.closesOn,
            "latitude" to t.latitude, "longitude" to t.longitude,
        ) },
    )
    override fun findById(id: String): Trail? = store.findById(id)
    override fun all(): List<Trail> = store.all()
    override fun save(trail: Trail) = store.save(trail)
}

class JdbcNotificationRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<Notification>(
    jdbc, "notifications",
    RowMapper { rs, _ -> Notification(
        rs.uuid("id"), rs.uuid("recipient_id"), rs.optionalUuid("hike_id"), rs.getString("type"),
        rs.getString("subject"), rs.getString("body"), rs.optionalInstant("sent_at"), rs.getString("weather_warning"),
        rs.getString("status"), rs.optionalInstant("created_at"),
    ) },
    { n -> mapOf(
        "id" to n.id, "recipient_id" to n.recipientId, "hike_id" to n.hikeId, "type" to n.type, "subject" to n.subject,
        "body" to n.body, "sent_at" to n.sentAt.sqlTime(), "weather_warning" to n.weatherWarning,
        "status" to n.status, "created_at" to n.createdAt.sqlTime(),
    ) },
), NotificationRepository

class JdbcTrailUsageReportRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<TrailUsageReport>(
    jdbc, "trail_usage_reports",
    RowMapper { rs, _ -> TrailUsageReport(
        rs.uuid("id"), rs.getString("trail_id"), UsagePeriod(rs.date("period_from"), rs.date("period_to")),
        UsageStatistics(rs.getInt("hike_count"), rs.getInt("participant_count"), rs.getInt("cancelled_hike_count")),
        rs.uuid("generated_by"),
    ) },
    { r -> mapOf(
        "id" to r.id, "trail_id" to r.trailId, "period_from" to r.period.from, "period_to" to r.period.to,
        "hike_count" to r.statistics.hikeCount, "participant_count" to r.statistics.participantCount,
        "cancelled_hike_count" to r.statistics.cancelledHikeCount, "generated_by" to r.generatedBy,
    ) },
), TrailUsageReportRepository
