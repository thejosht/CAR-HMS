package application.usecases

import application.dtos.queries.TrailUsageRequest
import application.dtos.queries.TrailUsageView

interface GenerateTrailUsageReport {
    fun generateTrailUsageReport(request: TrailUsageRequest): TrailUsageView
}
