package infrastructure.persistence

import com.fasterxml.jackson.databind.ObjectMapper
import domain.hikemanagement.*
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate

class JdbcHikeRepository(jdbc: NamedParameterJdbcTemplate, json: ObjectMapper) : JdbcRepository<Hike>(
    jdbc, "hikes",
    RowMapper { rs, _ ->
        Hike(
            rs.uuid("id"), HikeDetails(
                rs.getString("title"), rs.getString("description"), rs.dateTime("starts_at"),
                rs.getInt("expected_duration_minutes"), rs.dateTime("registration_deadline"), rs.getInt("capacity"),
            ), rs.getString("trail_id"), rs.getString("trail_name"), rs.getString("difficulty"), rs.getString("meeting_point"),
            rs.uuid("organizer_id"), rs.getString("status"), json.readColumn(rs, "sign_up_ids"), json.readColumn(rs, "history"),
        )
    },
    { h -> mapOf(
        "id" to h.id, "title" to h.details.title, "description" to h.details.description, "starts_at" to h.details.startsAt,
        "expected_duration_minutes" to h.details.expectedDurationMinutes, "registration_deadline" to h.details.registrationDeadline,
        "capacity" to h.details.capacity, "trail_id" to h.trailId, "trail_name" to h.trailName,
        "difficulty" to h.difficulty, "meeting_point" to h.meetingPoint, "organizer_id" to h.organizerId, "status" to h.status,
        "sign_up_ids" to json.json(h.signUpIds), "history" to json.json(h.history),
    ) },
), HikeRepository

class JdbcSignUpRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<SignUp>(
    jdbc, "sign_ups",
    RowMapper { rs, _ -> SignUp(
        rs.uuid("id"), rs.uuid("hike_id"), rs.uuid("hiker_id"), rs.getString("status"),
        rs.instant("registered_at"), rs.getObject("waitlist_position", Integer::class.java)?.toInt(),
    ) },
    { s -> mapOf(
        "id" to s.id, "hike_id" to s.hikeId, "hiker_id" to s.hikerId, "status" to s.status,
        "registered_at" to s.registeredAt.sqlTime(), "waitlist_position" to s.waitlistPosition,
    ) },
), SignUpRepository
