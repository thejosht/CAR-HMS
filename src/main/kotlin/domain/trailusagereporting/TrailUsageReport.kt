package domain.trailusagereporting

import domain.shared.Repository
import java.time.LocalDate
import java.util.UUID

data class UsagePeriod(val from: LocalDate, val to: LocalDate)
data class UsageStatistics(val hikeCount: Int, val participantCount: Int, val cancelledHikeCount: Int)
data class TrailUsageReport(val id: UUID, val trailId: String, val period: UsagePeriod, val statistics: UsageStatistics, val generatedBy: UUID)
interface TrailUsageReportRepository : Repository<TrailUsageReport>

interface TrailUsageReportFactory {
    fun create(trailId: String, period: UsagePeriod, statistics: UsageStatistics, generatedBy: UUID): TrailUsageReport
}

class TrailUsageFacade(
    private val reports: TrailUsageReportRepository,
    private val factory: TrailUsageReportFactory,
) {
    fun generate(trailId: String, period: UsagePeriod, statistics: UsageStatistics, generatedBy: UUID): TrailUsageReport {
        val report = factory.create(trailId, period, statistics, generatedBy)
        reports.save(report)
        return report
    }
}
