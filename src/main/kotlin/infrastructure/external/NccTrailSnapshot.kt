package infrastructure.external

import application.services.ExternalServiceUnavailable
import application.services.NccTrailService
import com.fasterxml.jackson.databind.ObjectMapper
import domain.trailinformation.Difficulty
import domain.trailinformation.Trail
import org.springframework.core.io.Resource
import java.io.IOException
import java.time.Clock
import java.time.LocalDate

data class NccTrailRecord(
    val id: String, val name: String, val difficulty: String, val season: String,
    val latitude: Double, val longitude: Double,
)

data class NccDataset(val source: String, val retrievedOn: LocalDate, val records: List<NccTrailRecord>)

class NccTrailSnapshot(
    private val resource: Resource,
    private val json: ObjectMapper,
    private val clock: Clock,
) : NccTrailService {
    private val records by lazy {
        try {
            val dataset = resource.inputStream.use { json.readValue(it, NccDataset::class.java) }
            require(dataset.records.isNotEmpty())
            require(dataset.records.map { it.id }.distinct().size == dataset.records.size)
            require(dataset.records.all {
                it.name.isNotBlank() && it.id.startsWith("ncc-") &&
                    Difficulty.entries.any { level -> level.name == it.difficulty } &&
                    it.season in setOf("YEAR_ROUND", "SUMMER", "WINTER") &&
                    it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
            })
            dataset.records.associateBy { it.id }
        } catch (_: IOException) {
            throw ExternalServiceUnavailable("NCC")
        } catch (_: IllegalArgumentException) {
            throw ExternalServiceUnavailable("NCC")
        }
    }

    override fun listTrails(): List<Trail> {
        val today = LocalDate.now(clock)
        return records.values.map { it.toTrail(today, upcoming = true) }
    }

    override fun findTrail(trailId: String): Trail? =
        records[trailId]?.toTrail(LocalDate.now(clock), upcoming = true)

    override fun findTrail(trailId: String, date: LocalDate): Trail? =
        records[trailId]?.toTrail(date, upcoming = false)

    private fun NccTrailRecord.toTrail(date: LocalDate, upcoming: Boolean): Trail {
        val year = date.year
        // The NCC layer gives seasons, not exact opening dates.
        val (opens, closes) = when (season) {
            "SUMMER" -> {
                val summerYear = if (upcoming && date.isAfter(LocalDate.of(year, 11, 30))) year + 1 else year
                LocalDate.of(summerYear, 5, 1) to LocalDate.of(summerYear, 11, 30)
            }
            "WINTER" -> {
                val startYear = if (date.monthValue <= 4) year - 1 else year
                LocalDate.of(startYear, 12, 1) to LocalDate.of(startYear + 1, 4, 30)
            }
            else -> LocalDate.of(year, 1, 1) to LocalDate.of(year + 1, 12, 31)
        }
        return Trail(id, name, difficulty, "NCC segment start: $latitude, $longitude",
            true, opens, closes, latitude, longitude)
    }
}
