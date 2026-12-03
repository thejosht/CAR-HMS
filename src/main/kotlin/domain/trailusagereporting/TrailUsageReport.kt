package domain.trailusagereporting

import domain.shared.Repository
import java.time.LocalDate
import java.util.UUID

data class UsagePeriod(val from: LocalDate, val to: LocalDate)
data class UsageStatistics(val hikeCount: Int, val participantCount: Int, val cancelledHikeCount: Int)
data class TrailUsageReport(val id: UUID, val trailId: String, val period: UsagePeriod, val statistics: UsageStatistics, val generatedBy: UUID)
interface TrailUsageReportRepository : Repository<TrailUsageReport>
