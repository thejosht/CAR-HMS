package infrastructure.persistence

import com.fasterxml.jackson.databind.ObjectMapper
import domain.identityandaccess.*
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate

class JdbcUserAccountRepository(jdbc: NamedParameterJdbcTemplate, json: ObjectMapper) : JdbcRepository<UserAccount>(
    jdbc, "user_accounts",
    RowMapper { rs, _ -> UserAccount(rs.uuid("id"), rs.uuid("hiker_id"), rs.getString("email"), rs.getString("password_hash"), json.readColumn(rs, "roles")) },
    { a -> mapOf("id" to a.id, "hiker_id" to a.hikerId, "email" to a.email, "password_hash" to a.passwordHash, "roles" to json.json(a.roles)) },
), UserAccountRepository

class JdbcInvitationCodeRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<InvitationCode>(
    jdbc, "invitation_codes",
    RowMapper { rs, _ -> InvitationCode(rs.uuid("id"), rs.getString("code"), rs.optionalUuid("used_by"), rs.optionalInstant("used_at")) },
    { i -> mapOf("id" to i.id, "code" to i.code, "used_by" to i.usedBy, "used_at" to i.usedAt.sqlTime()) },
), InvitationCodeRepository
