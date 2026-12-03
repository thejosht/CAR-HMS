package domain.trailinformation

import java.time.LocalDate

// Opening dates are inclusive.
data class Trail(
    val id: String, val name: String, val difficulty: String, val meetingPoint: String,
    val hikingPermitted: Boolean, val opensOn: LocalDate, val closesOn: LocalDate,
)
interface TrailRepository {
    fun findById(id: String): Trail?
    fun save(trail: Trail)
    fun all(): List<Trail>
}
class TrailFacade(private val trails: TrailRepository)
