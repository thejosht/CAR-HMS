package infrastructure.persistence

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import domain.shared.Repository
import org.postgresql.util.PGobject
import org.springframework.jdbc.core.RowMapper
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import java.sql.ResultSet
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

internal class JdbcStore<K : Any, T>(
    private val jdbc: NamedParameterJdbcTemplate,
    private val table: String,
    private val mapper: RowMapper<T>,
    private val values: (T) -> Map<String, Any?>,
) {
    fun findById(id: K): T? = jdbc.query("SELECT * FROM $table WHERE id = :id", mapOf("id" to id), mapper).singleOrNull()

    fun all(): List<T> = jdbc.query("SELECT * FROM $table ORDER BY id", mapper)

    fun save(value: T) {
        val fields = values(value)
        val columns = fields.keys.joinToString(", ")
        val parameters = fields.keys.joinToString(", ") { ":$it" }
        val updates = fields.keys.filter { it != "id" }.joinToString(", ") { "$it = EXCLUDED.$it" }
        jdbc.update("INSERT INTO $table ($columns) VALUES ($parameters) ON CONFLICT (id) DO UPDATE SET $updates", fields)
    }
}

abstract class JdbcRepository<T>(
    jdbc: NamedParameterJdbcTemplate,
    table: String,
    mapper: RowMapper<T>,
    values: (T) -> Map<String, Any?>,
) : Repository<T> {
    private val store = JdbcStore<UUID, T>(jdbc, table, mapper, values)
    override fun findById(id: UUID): T? = store.findById(id)
    override fun all(): List<T> = store.all()
    override fun save(entity: T) = store.save(entity)
}

internal fun ResultSet.uuid(name: String): UUID = getObject(name, UUID::class.java)
internal fun ResultSet.optionalUuid(name: String): UUID? = getObject(name, UUID::class.java)
internal fun ResultSet.date(name: String): LocalDate = getObject(name, LocalDate::class.java)
internal fun ResultSet.dateTime(name: String): LocalDateTime = getObject(name, LocalDateTime::class.java)
internal fun ResultSet.instant(name: String): Instant = requireNotNull(optionalInstant(name))
internal fun ResultSet.optionalInstant(name: String): Instant? = getObject(name, OffsetDateTime::class.java)?.toInstant()
internal fun Instant?.sqlTime(): OffsetDateTime? = this?.atOffset(ZoneOffset.UTC)
internal fun ObjectMapper.json(value: Any): PGobject = PGobject().apply {
    type = "jsonb"
    this.value = writeValueAsString(value)
}
internal inline fun <reified T> ObjectMapper.readColumn(rs: ResultSet, name: String): T = readValue(rs.getString(name))
