package application.usecases.implementation

import application.dtos.queries.TrailView
import application.services.ExternalServiceUnavailable
import application.services.NccTrailService
import application.services.SessionProvider
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import domain.trailinformation.Trail
import domain.trailinformation.TrailFacade

class TrailCatalog(
    private val trails: TrailFacade,
    private val ncc: NccTrailService,
    private val sessions: SessionProvider,
) {
    fun list(name: String?): List<TrailView> {
        val caller = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)
        if (caller.role !in setOf("ORGANIZER", "ADMIN")) throw RequestRejected("organizer or administrator access is required", RejectionKind.FORBIDDEN)
        val cached = trails.cachedTrails()
        val published = try { ncc.listTrails() } catch (unavailable: ExternalServiceUnavailable) {
            if (cached.isEmpty()) throw unavailable
            emptyList()
        }
        return (cached + published).associateBy { it.id }.values
            .filter { name.isNullOrBlank() || it.name.contains(name, ignoreCase = true) }
            .sortedWith(compareBy<Trail> { it.name.lowercase() }.thenBy { it.id })
            .map { TrailView(it.id, it.name, it.difficulty, it.meetingPoint, it.hikingPermitted, it.opensOn, it.closesOn) }
    }

    fun requireTrail(id: String): Trail {
        if (id.isBlank()) throw RequestRejected("a trail is required")
        return trails.cachedTrail(id) ?: ncc.findTrail(id)?.takeIf { it.id == id }
            ?: throw RequestRejected("the trail does not exist", RejectionKind.NOT_FOUND)
    }
}
