package infrastructure.persistence

import domain.hikermanagement.*
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate

class JdbcHikerRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<Hiker>(
    jdbc, "hikers",
    RowMapper { rs, _ ->
        Hiker(
            rs.uuid("id"),
            Profile(
                rs.getString("name"), rs.getString("email"), rs.getString("phone"), rs.getString("address"),
                rs.date("date_of_birth"), rs.getString("emergency_contact_name"), rs.getString("emergency_contact_phone"),
                rs.getString("skill_level"),
            ),
            rs.uuid("account_id"),
            LiabilityWaiver(rs.getBoolean("waiver_accepted"), rs.optionalInstant("waiver_accepted_at"), rs.getString("guardian_name")),
        )
    },
    { h -> mapOf(
        "id" to h.id, "account_id" to h.accountId, "name" to h.profile.name,
        "email" to h.profile.email, "phone" to h.profile.phone, "address" to h.profile.address,
        "date_of_birth" to h.profile.dateOfBirth, "emergency_contact_name" to h.profile.emergencyContactName,
        "emergency_contact_phone" to h.profile.emergencyContactPhone, "skill_level" to h.profile.skillLevel,
        "waiver_accepted" to h.waiver.accepted, "waiver_accepted_at" to h.waiver.acceptedAt.sqlTime(),
        "guardian_name" to h.waiver.guardianName,
    ) },
), HikerRepository

class JdbcMembershipRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<Membership>(
    jdbc, "memberships",
    RowMapper { rs, _ -> Membership(rs.uuid("id"), rs.uuid("hiker_id"), rs.getString("status"), rs.instant("activated_at")) },
    { m -> mapOf("id" to m.id, "hiker_id" to m.hikerId, "status" to m.status, "activated_at" to m.activatedAt.sqlTime()) },
), MembershipRepository

class JdbcCertificationRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<Certification>(
    jdbc, "certifications",
    RowMapper { rs, _ ->
        Certification(rs.uuid("id"), rs.uuid("hiker_id"), CertificationDetails(
            rs.getString("number"), rs.date("issued_on"), rs.date("expires_on"), rs.getString("organizer_level"),
        ))
    },
    { c -> mapOf(
        "id" to c.id, "hiker_id" to c.hikerId, "number" to c.details.number, "issued_on" to c.details.issuedOn,
        "expires_on" to c.details.expiresOn, "organizer_level" to c.details.organizerLevel,
    ) },
), CertificationRepository
