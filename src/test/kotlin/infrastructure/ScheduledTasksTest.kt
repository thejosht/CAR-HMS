package infrastructure

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import contracts.RecordingEmailService
import contracts.StubNccTrailService
import contracts.StubWeatherService
import contracts.TestClock
import domain.hikemanagement.HikeRepository
import domain.notifications.NotificationRepository
import domain.shared.RequestRejected
import domain.trailinformation.Trail
import infrastructure.scheduling.HikeTasks
import infrastructure.security.WebSessionProvider
import application.usecases.implementation.CarHmsFacade
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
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
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Tag("postgres")
@SpringBootTest(
    classes = [CarHmsApplication::class, BusinessApiTestPorts::class],
    properties = ["carhms.demo-mode=true", "carhms.external-services-enabled=false", "carhms.scheduling-enabled=false"],
)
@AutoConfigureMockMvc
class ScheduledTasksTest @Autowired constructor(
    private val mvc: MockMvc,
    private val json: ObjectMapper,
    private val tasks: HikeTasks,
    private val sessions: WebSessionProvider,
    private val commands: CarHmsFacade,
    private val hikes: HikeRepository,
    private val notifications: NotificationRepository,
    private val clock: TestClock,
    private val ncc: StubNccTrailService,
    private val email: RecordingEmailService,
    private val weather: StubWeatherService,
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

    @BeforeEach
    fun clearFixtures() {
        jdbc.execute("TRUNCATE TABLE notifications, sign_ups, hikes, trails, trail_usage_reports, domain_events")
        clock.time = Instant.parse("2026-10-18T13:00:00Z")
        ncc.trails.clear()
        ncc.available = true
        email.sent.clear()
        email.available = true
        weather.requests.clear()
        weather.available = true
        weather.forecast = "clear"
    }

    private fun call(method: HttpMethod, path: String, status: Int, session: MockHttpSession? = null, body: Any? = null): MvcResult {
        val req = request(method, path)
        if (session != null) req.session(session)
        if (method != HttpMethod.GET) {
            val csrf = get("/api/auth/csrf")
            if (session != null) csrf.session(session)
            val cookie = requireNotNull(mvc.perform(csrf).andReturn().response.getCookie("XSRF-TOKEN"))
            req.cookie(cookie).header("X-XSRF-TOKEN", cookie.value)
        }
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
        val result = mvc.perform(req).andReturn()
        assertEquals(status, result.response.status, "$method $path: ${result.response.contentAsString}")
        return result
    }

    private fun post(path: String, status: Int, session: MockHttpSession? = null, body: Any? = null) =
        call(HttpMethod.POST, path, status, session, body)

    private fun MvcResult.data(): JsonNode = json.readTree(response.contentAsString)

    private fun login(email: String, password: String) = post("/api/auth/login", 200, body = mapOf("email" to email, "password" to password))
        .request.getSession(false) as MockHttpSession

    private fun admin() = login("admin@example.test", "CairnDemoAdmin26!")
    private fun organizer() = login("organizer@example.test", "CairnDemoOrganizer26!")
    private fun hiker() = login("hiker@example.test", "CairnDemoHiker26!")

    private fun create(organizer: MockHttpSession, capacity: Int = 2): UUID {
        val trail = Trail("schedule-trail", "Test Trail", "EASY", "Test entrance", true,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        ncc.trails[trail.id] = trail
        return UUID.fromString(post("/api/hikes", 201, organizer, mapOf(
            "title" to "Tomorrow hike", "description" to "Test schedule", "trailId" to trail.id,
            "startsAt" to "2026-10-19T10:00:00", "expectedDurationMinutes" to 90,
            "registrationDeadline" to "2026-10-18T18:00:00", "capacity" to capacity,
        )).data()["hikeId"].asText())
    }

    private fun signup(id: UUID, session: MockHttpSession) = post("/api/hikes/$id/registrations", 201, session).data()

    @Test
    fun `administrator can close and finish hikes without changing the application clock`() {
        val organizer = organizer()
        val hiker = hiker()
        val administrator = admin()
        val id = create(organizer)
        val registration = signup(id, hiker)
        val beforeDeadline = post("/api/admin/demo/close-hikes", 200, administrator).data()
        assertTrue(beforeDeadline["closedHikeIds"].isEmpty)
        val atDeadline = mapOf("now" to "2026-10-18T22:00:00Z")
        val closed = post("/api/admin/demo/close-hikes", 200, administrator, atDeadline).data()
        assertEquals(listOf(id.toString()), closed["closedHikeIds"].map { it.asText() })
        assertEquals("CLOSED", hikes.findById(id)?.status)
        assertEquals("SYSTEM_TASK", hikes.findById(id)?.history?.last()?.sourceType)
        assertEquals(Instant.parse("2026-10-18T22:00:00Z"), hikes.findById(id)?.history?.last()?.at)
        assertTrue(post("/api/admin/demo/close-hikes", 200, administrator, atDeadline).data()["closedHikeIds"].isEmpty)
        post("/api/registrations/${registration["registrationId"].asText()}/cancel", 409, hiker)
        val afterDate = mapOf("now" to "2026-10-20T04:00:00Z")
        post("/api/admin/demo/close-hikes", 200, administrator, afterDate)
        post("/api/admin/demo/close-hikes", 200, administrator, afterDate)
        val finished = requireNotNull(hikes.findById(id))
        assertEquals("FINISHED", finished.status)
        assertEquals(listOf("OPEN", "CLOSED", "FINISHED"), finished.history.map { it.status })
        assertEquals("SYSTEM_TASK", finished.history.last().sourceType)
        assertEquals(Instant.parse("2026-10-18T13:00:00Z"), clock.instant())
        val eventNames = jdbc.queryForList("SELECT name FROM domain_events WHERE aggregate_id = ?", String::class.java, id)
        assertEquals(1, eventNames.count { it == "HikeClosed" })
        assertEquals(1, eventNames.count { it == "HikeFinished" })
    }

    @Test
    fun `reminders are administrator only and repeated runs do not resend them`() {
        val organizer = organizer()
        val hiker = hiker()
        val administrator = admin()
        val id = create(organizer, 1)
        assertEquals("CONFIRMED", signup(id, hiker)["status"].asText())
        assertEquals("WAITLISTED", signup(id, organizer)["status"].asText())
        post("/api/admin/demo/close-hikes", 403, organizer)
        post("/api/admin/demo/send-reminders", 403, hiker)
        post("/api/admin/demo/send-reminders", 401)
        post("/api/admin/demo/send-reminders", 400, administrator, mapOf("now" to "not-a-date"))
        weather.forecast = "rain and snow"
        val summary = post("/api/admin/demo/send-reminders", 200, administrator).data()
        assertEquals(1, summary["sent"].asInt())
        assertEquals(0, summary["queued"].asInt())
        val reminder = notifications.all().single { it.type == "HIKE_REMINDER" }
        assertEquals("rain and snow", reminder.weatherWarning)
        assertTrue(reminder.body.contains("Meeting point: Test entrance"))
        assertTrue(reminder.body.contains("Weather warning: rain and snow expected."))
        assertEquals(1, email.sent.count { it.type == "HIKE_REMINDER" })
        assertEquals(1, weather.requests.size)
        val repeated = post("/api/admin/demo/send-reminders", 200, administrator).data()
        assertEquals(0, repeated["sent"].asInt())
        assertEquals(0, repeated["queued"].asInt())
        assertEquals(1, weather.requests.size)
        assertEquals(listOf("ADMIN"), call(HttpMethod.GET, "/api/auth/me", 200, administrator).data()["roles"].map { it.asText() })
        assertNull(sessions.current())
    }

    @Test
    fun `weather outage still delivers a reminder with the hike details`() {
        val organizer = organizer()
        val id = create(organizer)
        signup(id, hiker())
        weather.available = false
        val summary = post("/api/admin/demo/send-reminders", 200, admin()).data()
        assertEquals(1, summary["sent"].asInt())
        val reminder = notifications.all().single { it.type == "HIKE_REMINDER" }
        assertNull(reminder.weatherWarning)
        assertFalse(reminder.body.contains("Weather warning"))
        assertTrue(reminder.body.contains("Test entrance"))
        assertEquals("SENT", reminder.status)
    }

    @Test
    fun `mail retry delivers valid queued messages without sending obsolete reminders`() {
        val organizer = organizer()
        val hiker = hiker()
        val administrator = admin()
        val id = create(organizer)
        email.available = false
        signup(id, hiker)
        val other = signup(id, organizer)
        val summary = post("/api/admin/demo/send-reminders", 200, administrator).data()
        assertEquals(0, summary["sent"].asInt())
        assertEquals(2, summary["queued"].asInt())
        assertEquals(4, notifications.all().count { it.status == "PENDING" })
        assertEquals(0, tasks.retryEmail())
        post("/api/registrations/${other["registrationId"].asText()}/cancel", 204, organizer)
        email.available = true
        assertEquals(2, tasks.retryEmail())
        assertEquals(0, tasks.retryEmail())
        assertEquals(2, notifications.all().count { it.status == "SENT" })
        assertEquals(2, notifications.all().count { it.status == "DISCARDED" })
        assertEquals(1, email.sent.count { it.type == "HIKE_REMINDER" })

        signup(id, organizer)
        val next = post("/api/admin/demo/send-reminders", 200, administrator).data()
        assertEquals(1, next["sent"].asInt())
        assertEquals(2, notifications.all().count { it.type == "HIKE_REMINDER" && it.status == "SENT" })
        assertEquals(0, post("/api/admin/demo/send-reminders", 200, administrator).data()["sent"].asInt())
    }

    @Test
    fun `system identity exists only while a trusted task is running`() {
        assertNull(sessions.current())
        assertThrows(RequestRejected::class.java) { commands.closeExpiredHikes() }
        assertThrows(RequestRejected::class.java) { commands.finishPastHikes() }
        assertThrows(RequestRejected::class.java) { commands.retryPendingNotifications() }
        assertThrows(IllegalStateException::class.java) {
            sessions.asSystem {
                assertEquals("SYSTEM_TASK", sessions.current()?.role)
                error("Test task failure")
            }
        }
        assertNull(sessions.current())
    }
}
