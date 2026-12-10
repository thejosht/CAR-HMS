package infrastructure

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import contracts.RecordingEmailService
import contracts.StubNccTrailService
import contracts.StubWeatherService
import contracts.TestClock
import domain.identityandaccess.InvitationCode
import domain.identityandaccess.InvitationCodeRepository
import domain.identityandaccess.UserAccountRepository
import domain.notifications.NotificationRepository
import domain.trailinformation.Trail
import domain.trailusagereporting.TrailUsageReportRepository
import infrastructure.persistence.CommandTransactions
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@Tag("postgres")
@SpringBootTest(
    classes = [CarHmsApplication::class, BusinessApiTestPorts::class],
    properties = ["carhms.domain-enabled=true", "carhms.demo-mode=true", "carhms.external-services-enabled=false", "carhms.scheduling-enabled=false"],
)
@AutoConfigureMockMvc
class BusinessApiTest @Autowired constructor(
    private val mvc: MockMvc,
    private val json: ObjectMapper,
    private val accounts: UserAccountRepository,
    private val invitations: InvitationCodeRepository,
    private val notifications: NotificationRepository,
    private val reports: TrailUsageReportRepository,
    private val transactions: CommandTransactions,
    private val ncc: StubNccTrailService,
    private val email: RecordingEmailService,
    private val clock: TestClock,
    private val jdbc: JdbcTemplate,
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

    private fun call(method: HttpMethod, path: String, status: Int, session: MockHttpSession? = null, body: Any? = null): MvcResult {
        val req = request(method, path)
        if (session != null) req.session(session)
        if (method != HttpMethod.GET) {
            val csrfRequest = get("/api/auth/csrf")
            if (session != null) csrfRequest.session(session)
            val token = requireNotNull(mvc.perform(csrfRequest).andReturn().response.getCookie("XSRF-TOKEN"))
            req.cookie(token).header("X-XSRF-TOKEN", token.value)
        }
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
        val result = mvc.perform(req).andReturn()
        assertEquals(status, result.response.status, "${method.name()} $path: ${result.response.contentAsString}")
        return result
    }

    private fun MvcResult.data(): JsonNode = json.readTree(response.contentAsString)
    private fun getJson(path: String, session: MockHttpSession? = null) = call(HttpMethod.GET, path, 200, session).data()
    private fun post(path: String, code: Int, session: MockHttpSession? = null, body: Any? = null) =
        call(HttpMethod.POST, path, code, session, body)
    private fun put(path: String, code: Int, session: MockHttpSession, body: Any) = call(HttpMethod.PUT, path, code, session, body)

    private fun login(email: String, password: String) = post("/api/auth/login", 200, body = mapOf("email" to email, "password" to password))
        .request.getSession(false) as MockHttpSession
    private fun admin() = login("admin@example.test", "CairnDemoAdmin26!")
    private fun organizer() = login("organizer@example.test", "CairnDemoOrganizer26!")
    private fun hiker() = login("hiker@example.test", "CairnDemoHiker26!")

    private fun invitation(): String {
        val code = "TEST-${UUID.randomUUID()}"
        transactions.write { invitations.save(InvitationCode(UUID.randomUUID(), code)) }
        return code
    }

    private fun profile(email: String) = mapOf(
        "name" to "New Hiker", "email" to email, "phone" to "6135550123",
        "address" to "123 Test Street", "dateOfBirth" to "2000-01-01",
        "emergencyContactName" to "Test Contact", "emergencyContactPhone" to "6135550124", "skillLevel" to "INTERMEDIATE",
    )

    private fun register(): Pair<String, MockHttpSession> {
        val email = "${UUID.randomUUID()}@example.test"
        val body = profile(email) + mapOf("invitationCode" to invitation(), "password" to "TestPassword!123", "waiverAccepted" to true)
        val id = post("/api/hikers", 201, body = body).data()["hikerId"].asText()
        return id to login(email, "TestPassword!123")
    }

    private fun trail(): Trail {
        val id = "trail-${UUID.randomUUID()}"
        return Trail(id, id, "MODERATE", "Test entrance", true, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)).also {
            ncc.trails[id] = it
        }
    }

    private fun hikeBody(trail: Trail, day: Int = 21, capacity: Int = 2) = mapOf(
        "title" to "Test hike", "description" to "Test description", "trailId" to trail.id,
        "startsAt" to LocalDateTime.of(2026, 10, day, 10, 0).toString(),
        "expectedDurationMinutes" to 90,
        "registrationDeadline" to "2026-10-20T10:00:00", "capacity" to capacity,
    )

    private fun create(trail: Trail, organizer: MockHttpSession, day: Int = 21, capacity: Int = 2) =
        post("/api/hikes", 201, organizer, hikeBody(trail, day, capacity)).data()

    @Test
    fun `registration and profile changes respect identity and keep private fields private`() {
        val address = "${UUID.randomUUID()}@example.test"
        val code = invitation()
        val input = profile(address) + mapOf("invitationCode" to code, "password" to "TestPassword!123", "waiverAccepted" to true)
        val id = post("/api/hikers", 201, body = input).data()["hikerId"].asText()
        assertEquals("INVALID_REQUEST", post("/api/hikers", 400, body = input).data()["code"].asText())
        assertEquals("CONFLICT", post("/api/hikers", 409, body = input + ("invitationCode" to invitation())).data()["code"].asText())
        val minor = input + mapOf("invitationCode" to invitation(), "email" to "${UUID.randomUUID()}@example.test", "dateOfBirth" to "2015-01-01")
        post("/api/hikers", 400, body = minor)
        val session = login(address, "TestPassword!123")
        val initial = getJson("/api/me/profile", session)
        assertEquals(id, initial["hikerId"].asText())
        assertEquals("ACTIVE", initial["membershipStatus"].asText())
        assertEquals("123 Test Street", initial["address"].asText())
        assertTrue(initial["waiverAccepted"].asBoolean())
        assertFalse(initial.has("passwordHash"))

        val changedEmail = "updated-${UUID.randomUUID()}@example.test"
        val updated = put("/api/me/profile", 200, session, profile(changedEmail) + mapOf("name" to "Updated Hiker", "hikerId" to UUID.randomUUID())).data()
        assertEquals(id, updated["hikerId"].asText())
        assertEquals("Updated Hiker", updated["name"].asText())
        assertEquals(changedEmail, getJson("/api/auth/me", session)["email"].asText())
        assertNull(accounts.findByEmail(address))
        val administrator = admin()
        val entry = getJson("/api/admin/hikers", administrator).single { it["hikerId"].asText() == id }
        assertEquals(changedEmail, entry["email"].asText())
        assertEquals(setOf("hikerId", "name", "email", "membershipStatus", "roles", "certifications"), entry.fieldNames().asSequence().toSet())
        call(HttpMethod.GET, "/api/admin/hikers", 403, session)
        call(HttpMethod.GET, "/api/me/profile", 401)
    }

    @Test
    fun `administrators can change membership and certify an organizer`() {
        val (id, session) = register()
        val administrator = admin()
        put("/api/admin/hikers/$id/membership", 403, session, mapOf("membershipStatus" to "SUSPENDED"))
        put("/api/admin/hikers/$id/membership", 204, administrator, mapOf("membershipStatus" to "SUSPENDED"))
        assertEquals("SUSPENDED", getJson("/api/me/profile", session)["membershipStatus"].asText())
        put("/api/admin/hikers/$id/membership", 204, administrator, mapOf("membershipStatus" to "ACTIVE"))
        post("/api/admin/hikers/$id/certifications", 204, administrator, mapOf(
            "certificateNumber" to "TEST-CERT", "issuedOn" to "2026-01-01", "expiresOn" to "2026-12-31", "organizerLevel" to "DIFFICULT",
        ))
        val profile = getJson("/api/me/profile", session)
        assertEquals(setOf("HIKER", "ORGANIZER"), profile["roles"].map { it.asText() }.toSet())
        assertEquals("TEST-CERT", profile["certifications"][0]["certificateNumber"].asText())
        getJson("/api/hikes/manage", session)
    }

    @Test
    fun `browse and trail routes filter results and reject invalid requests`() {
        val organizer = organizer()
        val trail = trail()
        assertEquals(trail.id, getJson("/api/trails?name=${trail.name}", organizer).single()["trailId"].asText())
        assertEquals(trail.id, getJson("/api/trails?name=${trail.name}", hiker()).single()["trailId"].asText())
        call(HttpMethod.GET, "/api/trails", 401)
        val created = create(trail, organizer)
        assertEquals("OPEN", created["status"].asText())
        assertEquals(setOf("hikeId", "title", "description", "trailId", "trailName", "difficulty", "startsAt",
            "expectedDurationMinutes", "registrationDeadline", "capacity", "organizerId", "organizerName",
            "remainingPlaces", "matchesHikerSkill", "meetingPoint", "status", "canRegister", "canCancel"),
            created.fieldNames().asSequence().toSet())
        assertEquals("Test entrance", created["meetingPoint"].asText())
        assertTrue(created["canCancel"].asBoolean())
        val filtered = getJson("/api/hikes?trailName=${trail.name.uppercase()}&date=2026-10-21&difficulty=MODERATE").single()
        assertEquals(created["hikeId"], filtered["hikeId"])
        assertTrue(filtered["matchesHikerSkill"].isNull)
        assertFalse(filtered["canRegister"].asBoolean())
        assertFalse(filtered["canCancel"].asBoolean())
        assertTrue(getJson("/api/hikes?trailName=${trail.name}", hiker()).single()["canRegister"].asBoolean())
        call(HttpMethod.GET, "/api/hikes?date=bad-date", 400)
        call(HttpMethod.GET, "/api/hikes?difficulty=UNKNOWN", 400)
        post("/api/hikes", 403, hiker(), hikeBody(trail))
        post("/api/hikes", 404, organizer, hikeBody(trail) + ("trailId" to "unknown-trail"))
        ncc.available = false
        try {
            assertEquals(trail.id, getJson("/api/trails?name=${trail.name}", organizer).single()["trailId"].asText())
            create(trail, organizer, 22)
            assertEquals("SERVICE_UNAVAILABLE", post("/api/hikes", 503, organizer, hikeBody(trail) + ("trailId" to "uncached-trail")).data()["code"].asText())
        } finally { ncc.available = true }
    }

    @Test
    fun `full hikes allow waitlists and cancellation promotes the right participant`() {
        val organizer = organizer()
        val trail = trail()
        val hike = create(trail, organizer, capacity = 1)
        val id = hike["hikeId"].asText()
        val first = hiker()
        val (_, second) = register()
        val confirmed = post("/api/hikes/$id/registrations", 201, first).data()
        assertEquals("CONFIRMED", confirmed["status"].asText())
        assertTrue(confirmed["canCancel"].asBoolean())
        assertTrue(getJson("/api/hikes?trailName=${trail.name}&includeFull=true").isEmpty)
        val full = getJson("/api/hikes?trailName=${trail.name}&includeFull=true", second).single()
        assertEquals("FULL", full["status"].asText())
        assertEquals(0, full["remainingPlaces"].asInt())
        assertTrue(full["canRegister"].asBoolean())
        post("/api/hikes/$id/registrations", 409, first)

        email.available = false
        try {
            val waiting = post("/api/hikes/$id/registrations", 201, second).data()
            assertEquals("WAITLISTED", waiting["status"].asText())
            assertEquals(1, waiting["waitlistPosition"].asInt())
            val firstId = confirmed["registrationId"].asText()
            post("/api/registrations/$firstId/cancel", 403, second)
            post("/api/registrations/$firstId/cancel", 204, first)
            val promoted = getJson("/api/me/registrations", second).single { it["hikeId"].asText() == id }
            assertEquals("CONFIRMED", promoted["status"].asText())
            assertTrue(promoted["waitlistPosition"].isNull)
            assertTrue(notifications.all().any { it.hikeId.toString() == id && it.type == "PROMOTION" && it.status == "PENDING" })

            val (otherId, otherOrganizer) = register()
            val administrator = admin()
            post("/api/admin/hikers/$otherId/certifications", 204, administrator, mapOf(
                "certificateNumber" to "OTHER-CERT", "issuedOn" to "2026-01-01", "expiresOn" to "2026-12-31", "organizerLevel" to "DIFFICULT",
            ))
            assertTrue(getJson("/api/hikes/manage", otherOrganizer).none { it["hikeId"].asText() == id })
            post("/api/hikes/$id/cancel", 403, otherOrganizer, mapOf("reason" to "Not mine"))
            post("/api/hikes/$id/cancel", 204, administrator, mapOf("reason" to "Trail closed"))
            val cancelled = getJson("/api/me/registrations", second).single { it["hikeId"].asText() == id }
            assertEquals("CANCELLED", cancelled["status"].asText())
            assertFalse(cancelled["canCancel"].asBoolean())
            assertEquals("CANCELLED", getJson("/api/hikes/manage", organizer).single { it["hikeId"].asText() == id }["status"].asText())
        } finally { email.available = true }
    }

    @Test
    fun `trail usage report includes both dates and saves the statistics`() {
        val organizer = organizer()
        val administrator = admin()
        val hiker = hiker()
        val trail = trail()
        val first = create(trail, organizer, 21, capacity = 1)["hikeId"].asText()
        val cancelled = create(trail, organizer, 22)["hikeId"].asText()
        val outside = create(trail, organizer, 23)["hikeId"].asText()
        create(trail(), organizer, 21)
        for (id in listOf(first, cancelled, outside)) post("/api/hikes/$id/registrations", 201, hiker)
        val (_, waitingHiker) = register()
        assertEquals("WAITLISTED", post("/api/hikes/$first/registrations", 201, waitingHiker).data()["status"].asText())
        post("/api/hikes/$cancelled/cancel", 204, administrator, mapOf("reason" to "Cancelled for test"))
        val input = mapOf("trailId" to trail.id, "from" to "2026-10-21", "to" to "2026-10-22")
        post("/api/admin/reports/trail-usage", 403, organizer, input)
        val report = post("/api/admin/reports/trail-usage", 201, administrator, input).data()
        assertEquals(2, report["hikeCount"].asInt())
        assertEquals(1, report["participantCount"].asInt())
        assertEquals(1, report["cancelledHikeCount"].asInt())
        val reportId = UUID.fromString(report["reportId"].asText())
        val saved = requireNotNull(reports.findById(reportId))
        assertEquals(trail.id, saved.trailId)
        assertEquals(1, saved.statistics.participantCount)
        assertEquals(accounts.findByEmail("admin@example.test")?.id, saved.generatedBy)
        assertEquals(1L, requireNotNull(jdbc.queryForObject("SELECT count(*) FROM domain_events WHERE name = 'TrailUsageReportGenerated' AND aggregate_id = ?", Long::class.java, reportId)))
        val empty = post("/api/admin/reports/trail-usage", 201, administrator, input + mapOf("from" to "2026-10-25", "to" to "2026-10-25")).data()
        assertEquals(0, empty["hikeCount"].asInt())
        assertEquals(0, empty["participantCount"].asInt())
        assertEquals(0, empty["cancelledHikeCount"].asInt())
        post("/api/admin/reports/trail-usage", 400, administrator, input + ("from" to "2026-10-23"))
    }

    @Test
    fun `passed deadlines remove hikes from browse and block registration changes`() {
        val organizer = organizer()
        val hiker = hiker()
        val trail = trail()
        val id = create(trail, organizer)["hikeId"].asText()
        val registration = post("/api/hikes/$id/registrations", 201, hiker).data()
        val old = clock.time
        try {
            clock.time = old.plusSeconds(3 * 24 * 3600)
            assertTrue(getJson("/api/hikes?trailName=${trail.name}").isEmpty)
            val own = getJson("/api/me/registrations", hiker).single { it["hikeId"].asText() == id }
            assertFalse(own["canCancel"].asBoolean())
            post("/api/registrations/${registration["registrationId"].asText()}/cancel", 409, hiker)
            post("/api/hikes/$id/registrations", 409, hiker)
        } finally { clock.time = old }
    }
}

@TestConfiguration(proxyBeanMethods = false)
class BusinessApiTestPorts {
    @Bean @Primary fun testClock() = TestClock()
    @Bean fun email() = RecordingEmailService()
    @Bean fun weather() = StubWeatherService()
    @Bean fun ncc() = StubNccTrailService()
}
