package infrastructure.persistence

import com.fasterxml.jackson.databind.ObjectMapper
import domain.identityandaccess.*
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import java.sql.ResultSet

private fun accountRow(rs: ResultSet, json: ObjectMapper) = UserAccount(
    rs.uuid("id"), rs.optionalUuid("hiker_id"), rs.getString("email"),
    rs.getString("password_hash"), json.readColumn(rs, "roles"),
)

class JdbcUserAccountRepository(private val jdbc: NamedParameterJdbcTemplate, private val json: ObjectMapper) : JdbcRepository<UserAccount>(
    jdbc, "user_accounts",
    RowMapper { rs, _ -> accountRow(rs, json) },
    { a -> mapOf("id" to a.id, "hiker_id" to a.hikerId, "email" to a.email, "password_hash" to a.passwordHash, "roles" to json.json(a.roles)) },
), UserAccountRepository {
    override fun findByEmail(email: String): UserAccount? =
        jdbc.query("SELECT * FROM user_accounts WHERE lower(email) = lower(:email)", mapOf("email" to email),
            RowMapper { rs, _ -> accountRow(rs, json) }).singleOrNull()
}

class JdbcInvitationCodeRepository(jdbc: NamedParameterJdbcTemplate) : JdbcRepository<InvitationCode>(
    jdbc, "invitation_codes",
    RowMapper { rs, _ -> InvitationCode(rs.uuid("id"), rs.getString("code"), rs.optionalUuid("used_by"), rs.optionalInstant("used_at")) },
    { i -> mapOf("id" to i.id, "code" to i.code, "used_by" to i.usedBy, "used_at" to i.usedAt.sqlTime()) },
), InvitationCodeRepository
