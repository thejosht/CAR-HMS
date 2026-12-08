package infrastructure.config

import application.services.NccTrailService
import application.services.SessionProvider
import application.usecases.implementation.*
import domain.hikemanagement.HikeFacade
import domain.hikermanagement.HikerFacade
import domain.identityandaccess.IdentityFacade
import domain.shared.DomainEventBus
import domain.trailinformation.TrailFacade
import domain.trailusagereporting.*
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled"], havingValue = "true")
class WebApiConfig {
    @Bean fun hikerQueries(hikers: HikerFacade, identity: IdentityFacade, sessions: SessionProvider) =
        HikerQueries(hikers, identity, sessions)

    @Bean fun catalog(trails: TrailFacade, ncc: NccTrailService, sessions: SessionProvider) =
        TrailCatalog(trails, ncc, sessions)

    @Bean fun usageReporting(reports: TrailUsageReportRepository, factory: TrailUsageReportFactory) =
        TrailUsageFacade(reports, factory)

    @Bean fun generateTrailUsageReport(
        reports: TrailUsageFacade, hikes: HikeFacade, trails: TrailFacade, catalog: TrailCatalog,
        sessions: SessionProvider, clock: Clock, events: DomainEventBus,
    ) = GenerateTrailUsageReportHandler(reports, hikes, trails, catalog, sessions, clock, events)
}
