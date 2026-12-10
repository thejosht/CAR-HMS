package infrastructure.config

import application.dtos.queries.CreateHikeRequest
import application.services.ExternalServiceUnavailable
import application.services.NccTrailService
import application.usecases.AccountAccess
import application.usecases.implementation.CarHmsFacade
import domain.hikemanagement.HikeRepository
import domain.identityandaccess.UserAccountRepository
import domain.shared.RequestRejected
import domain.trailinformation.TrailRepository
import infrastructure.persistence.CommandTransactions
import infrastructure.security.authentication
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.core.annotation.Order
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDateTime

@Component
@Order(1)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(
    prefix = "carhms",
    name = ["domain-enabled", "persistence-enabled", "external-services-enabled", "demo-mode"],
    havingValue = "true",
)
class DataLoader(
    private val trails: TrailRepository,
    private val hikes: HikeRepository,
    private val accounts: UserAccountRepository,
    private val accountAccess: AccountAccess,
    private val ncc: NccTrailService,
    private val commands: CarHmsFacade,
    private val transactions: CommandTransactions,
    private val clock: Clock,
) : ApplicationRunner {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        try {
            transactions.write {
                if (trails.all().isEmpty()) {
                    ncc.listTrails().forEach(trails::save)
                }
                true
            }
        } catch (_: ExternalServiceUnavailable) {
            log.warn("Trail data is unavailable; skipping demo trail seeding")
        }

        try {
            transactions.write {
                if (hikes.all().isNotEmpty()) return@write true
                val account = accounts.findByEmail("organizer@example.test") ?: return@write true
                val organizer = accountAccess.currentUser(account.id) ?: return@write true
                val organizerId = organizer.hikerId ?: return@write true
                if ("ORGANIZER" !in organizer.roles) return@write true

                // Use the normal creation command so demo hikes follow the same rules as user-created hikes.
                val previous = SecurityContextHolder.getContext()
                SecurityContextHolder.setContext(SecurityContextHolder.createEmptyContext().apply {
                    authentication = organizer.authentication()
                })
                try {
                    val now = LocalDateTime.now(clock)
                    commands.createHike(CreateHikeRequest(
                        organizerId, "Greenbelt Pathway Walk", "A relaxed walk along the Greenbelt Pathway.",
                        "ncc-1", now.toLocalDate().plusDays(7).atTime(10, 0), 90,
                        now.toLocalDate().plusDays(5).atTime(18, 0), 15,
                    ))
                    commands.createHike(CreateHikeRequest(
                        organizerId, "Beaver / Chipmunk Trail Walk", "An easy walk on the Beaver and Chipmunk trail.",
                        "ncc-3", now.toLocalDate().plusDays(10).atTime(9, 30), 120,
                        now.toLocalDate().plusDays(8).atTime(18, 0), 20,
                    ))
                } finally {
                    SecurityContextHolder.setContext(previous)
                }
                true
            }
        } catch (error: RequestRejected) {
            log.warn("Skipping demo hikes: {}", error.message)
        } catch (_: ExternalServiceUnavailable) {
            log.warn("Trail data is unavailable; skipping demo hike seeding")
        }
    }
}
