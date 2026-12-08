package infrastructure

import application.dtos.queries.*
import application.services.Session
import application.usecases.implementation.CarHmsFacade
import contracts.*
import domain.identityandaccess.InvitationCode
import domain.shared.DomainEvent
import domain.shared.DomainEventBus
import domain.trailinformation.Trail
import domain.trailusagereporting.*
import infrastructure.persistence.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Tag("postgres")
@SpringBootTest(
    classes = [CarHmsApplication::class, PostgresTestPorts::class],
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = ["carhms.domain-enabled=true"],
)
class PostgresPersistenceTest @Autowired constructor(
    private val commands: CarHmsFacade,
    private val transactions: CommandTransactions,
    private val hikers: JdbcHikerRepository,
    private val memberships: JdbcMembershipRepository,
    private val certifications: JdbcCertificationRepository,
    private val accounts: JdbcUserAccountRepository,
    private val invitations: JdbcInvitationCodeRepository,
    private val hikes: JdbcHikeRepository,
    private val signUps: JdbcSignUpRepository,
    private val trails: JdbcTrailRepository,
    private val notifications: JdbcNotificationRepository,
    private val reports: JdbcTrailUsageReportRepository,
    private val events: DomainEventBus,
    private val jdbc: JdbcTemplate,
    private val sessions: StubSessionProvider,
    private val ncc: StubNccTrailService,
    private val clock: TestClock,
) {
    companion object {
        private val schema = "test_${UUID.randomUUID().toString().replace("-", "")}"

        @JvmStatic
        @DynamicPropertySource
        fun database(registry: DynamicPropertyRegistry) {
            val url = requireNotNull(System.getenv("CARHMS_TEST_DB_URL"))
            val separator = if ('?' in url) '&' else '?'
            registry.add("spring.datasource.url") { "${url}${separator}currentSchema=$schema" }
            registry.add("spring.datasource.username") { System.getenv("CARHMS_TEST_DB_USER") ?: "carhms" }
            registry.add("spring.datasource.password") { System.getenv("CARHMS_TEST_DB_PASSWORD") ?: "" }
            registry.add("spring.flyway.default-schema") { schema }
        }
    }

    private fun register(label: String): UUID {
        val invitation = InvitationCode(UUID.randomUUID(), "TEST-${UUID.randomUUID()}")
        val email = "$label-${UUID.randomUUID()}@example.test"
        val id = transactions.write {
            invitations.save(invitation)
            commands.registerHiker(RegisterHikerRequest(
                invitation.code, label, email, "test-password", "6135550101", "10 Main Street",
                LocalDate.of(2000, 5, 10), "Sam Martin", "6135550102", "INTERMEDIATE", true,
            ))
        }
        val hiker = requireNotNull(hikers.findById(id))
        assertEquals(email, hiker.profile.email)
        assertEquals("ACTIVE", memberships.all().single { it.hikerId == id }.status)
        assertEquals(id, accounts.findById(hiker.accountId)?.hikerId)
        assertEquals(hiker.accountId, invitations.findById(invitation.id)?.usedBy)
        assertEquals(clock.instant(), invitations.findById(invitation.id)?.usedAt)
        return id
    }

    private fun signIn(id: UUID, role: String) {
        val hiker = requireNotNull(hikers.findById(id))
        sessions.session = Session(hiker.accountId, id, role)
    }

    @Test
    fun `hikers and the full signup flow survive database round trips`() {
        val admin = register("admin")
        val organizer = register("organizer")
        val first = register("first")
        val second = register("second")
        val adminAccount = requireNotNull(hikers.findById(admin)).accountId
        val organizerAccount = requireNotNull(hikers.findById(organizer)).accountId
        transactions.write {
            val account = requireNotNull(accounts.findById(adminAccount))
            accounts.save(account.copy(roles = setOf("ADMIN", "HIKER")))
            signIn(admin, "ADMIN")
            commands.recordOrganizerCertification(RecordOrganizerCertificationRequest(
                adminAccount, organizer, "CERT-1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), "DIFFICULT",
            ))
        }
        assertEquals(setOf("HIKER", "ORGANIZER"), accounts.findById(organizerAccount)?.roles)
        assertEquals("CERT-1", certifications.all().single { it.hikerId == organizer }.details.number)
        val trail = Trail("test-trail", "Test Trail", "MODERATE", "Trail entrance", true,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), 45.297831, -75.821749)
        ncc.trails[trail.id] = trail
        val hikeId = transactions.write {
            signIn(organizer, "ORGANIZER")
            commands.createHike(CreateHikeRequest(
                organizer, "Test hike", "Database test", trail.id, LocalDateTime.parse("2026-10-21T10:00:00"),
                120, LocalDateTime.parse("2026-10-20T10:00:00"), 1,
            ))
        }
        assertEquals(trail, trails.findById(trail.id))

        val pool = Executors.newFixedThreadPool(2)
        val start = CountDownLatch(1)
        val registrations = try {
            val futures = listOf(first, second).map { hikerId ->
                pool.submit<UUID> {
                    start.await()
                    transactions.write {
                        signIn(hikerId, "HIKER")
                        commands.signUpForHike(SignUpForHikeRequest(hikerId, hikeId))
                    }
                }
            }
            start.countDown()
            futures.map { requireNotNull(signUps.findById(it.get(15, TimeUnit.SECONDS))) }
        } finally {
            pool.shutdownNow()
        }
        val confirmed = registrations.single { it.status == "CONFIRMED" }
        val waiting = registrations.single { it.status == "WAITLISTED" }
        assertEquals(1, waiting.waitlistPosition)
        val full = requireNotNull(hikes.findById(hikeId))
        assertEquals("FULL", full.status)
        assertEquals(registrations.map { it.id }.toSet(), full.signUpIds.toSet())
        assertEquals(listOf("OPEN", "FULL"), full.history.map { it.status })
        assertEquals(clock.instant(), full.history.last().at)

        transactions.write {
            signIn(confirmed.hikerId, "HIKER")
            commands.cancelSignUp(CancelSignUpRequest(confirmed.hikerId, confirmed.id))
        }
        assertEquals("CANCELLED", signUps.findById(confirmed.id)?.status)
        assertEquals("CONFIRMED", signUps.findById(waiting.id)?.status)
        assertNull(signUps.findById(waiting.id)?.waitlistPosition)
        assertEquals(waiting.registeredAt, signUps.findById(waiting.id)?.registeredAt)
        assertTrue(notifications.all().filter { it.hikeId == hikeId }.any { it.type == "PROMOTION" && it.status == "SENT" })
        assertTrue(jdbc.queryForList("SELECT name FROM domain_events WHERE aggregate_id = ?", String::class.java, waiting.id)
            .contains("SignUpPromotedFromWaitlist"))
        val report = TrailUsageReport(UUID.randomUUID(), trail.id, UsagePeriod(trail.opensOn, trail.closesOn),
            UsageStatistics(1, 1, 0), adminAccount)
        transactions.write { reports.save(report) }
        assertEquals(report, reports.findById(report.id))
    }

    @Test
    fun `failed writes roll back records and events`() {
        val invitation = InvitationCode(UUID.randomUUID(), "ROLLBACK-${UUID.randomUUID()}")
        assertThrows(IllegalStateException::class.java) {
            transactions.write {
                invitations.save(invitation)
                events.publish(DomainEvent("RollbackTest", invitation.id, clock.instant()))
                error("Stop this transaction")
            }
        }
        assertNull(invitations.findById(invitation.id))
        assertEquals(0L, requireNotNull(jdbc.queryForObject("SELECT count(*) FROM domain_events WHERE aggregate_id = ?", Long::class.java, invitation.id)))
    }
}

@TestConfiguration(proxyBeanMethods = false)
class PostgresTestPorts {
    @Bean @Primary fun testClock() = TestClock()
    @Bean fun sessions() = StubSessionProvider()
    @Bean fun email() = RecordingEmailService()
    @Bean fun weather() = StubWeatherService()
    @Bean fun ncc() = StubNccTrailService()
    @Bean fun passwords() = StubPasswordHasher()
}
