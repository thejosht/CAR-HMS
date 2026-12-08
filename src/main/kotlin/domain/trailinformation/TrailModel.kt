package domain.trailinformation

import domain.shared.RequestRejected
import java.time.LocalDate

// Opening dates are inclusive.
data class Trail(
    val id: String, val name: String, val difficulty: String, val meetingPoint: String,
    val hikingPermitted: Boolean, val opensOn: LocalDate, val closesOn: LocalDate,
    val latitude: Double? = null, val longitude: Double? = null,
) {
    fun validateForHike(date: LocalDate) {
        if (!hikingPermitted || date.isBefore(opensOn) || date.isAfter(closesOn) ||
            Difficulty.entries.none { it.name == difficulty }
        ) throw RequestRejected("the trail is not available for this hike")
    }
}

enum class Difficulty { EASY, MODERATE, DIFFICULT, VERY_DIFFICULT }
interface TrailRepository {
    fun findById(id: String): Trail?
    fun save(trail: Trail)
    fun all(): List<Trail>
}
class TrailFacade(private val trails: TrailRepository) {
    fun cachedTrails(): List<Trail> = trails.all()
    fun cachedTrail(id: String): Trail? = trails.findById(id)
    fun cache(trail: Trail) { trails.save(trail) }
}
