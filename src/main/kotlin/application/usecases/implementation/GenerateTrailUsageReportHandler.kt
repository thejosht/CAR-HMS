package application.usecases.implementation

import application.dtos.queries.TrailUsageRequest
import application.dtos.queries.TrailUsageView
import application.services.SessionProvider
import application.usecases.GenerateTrailUsageReport
import domain.hikemanagement.HikeFacade
import domain.shared.DomainEvent
import domain.shared.DomainEventBus
import domain.shared.RejectionKind
import domain.shared.RequestRejected
import domain.trailinformation.TrailFacade
import domain.trailusagereporting.TrailUsageFacade
import domain.trailusagereporting.UsagePeriod
import domain.trailusagereporting.UsageStatistics
import java.time.Clock

class GenerateTrailUsageReportHandler(
    private val reports: TrailUsageFacade,
    private val hikes: HikeFacade,
    private val trails: TrailFacade,
    private val catalog: TrailCatalog,
    private val sessions: SessionProvider,
    private val clock: Clock,
    private val events: DomainEventBus,
) : GenerateTrailUsageReport {
    override fun generateTrailUsageReport(request: TrailUsageRequest): TrailUsageView {
        val caller = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)
        if (caller.role != "ADMIN") throw RequestRejected("an administrator is required", RejectionKind.FORBIDDEN)
        if (request.from.isAfter(request.to)) throw RequestRejected("the report dates are invalid")

        val trail = catalog.requireTrail(request.trailId)
        val included = hikes.hikesOnTrail(trail.id, request.from, request.to)
        val cancelled = included.count { it.status == "CANCELLED" }
        val participants = included.filter { it.status != "CANCELLED" }.sumOf { hikes.confirmedCount(it.id) }
        val statistics = UsageStatistics(included.size, participants, cancelled)
        trails.cache(trail)
        val report = reports.generate(trail.id, UsagePeriod(request.from, request.to), statistics, caller.userId)
        events.publish(DomainEvent("TrailUsageReportGenerated", report.id, clock.instant()))
        return TrailUsageView(report.id, trail.id, trail.name, request.from, request.to, included.size, participants, cancelled)
    }
}
