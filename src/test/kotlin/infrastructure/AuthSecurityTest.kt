package infrastructure

import com.fasterxml.jackson.databind.ObjectMapper
import domain.identityandaccess.UserAccountRepository
import domain.identityandaccess.InvitationCodeRepository
import infrastructure.persistence.CommandTransactions
import infrastructure.security.AccountPasswords
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestComponent
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.*
import org.springframework.web.bind.annotation.*
import java.time.Instant
import java.util.UUID

@Tag("postgres")
@SpringBootTest(properties = ["carhms.demo-mode=true", "carhms.domain-enabled=false"])
@AutoConfigureMockMvc
@Import(SecurityProbeController::class)
class AuthSecurityTest @Autowired constructor(
    private val mvc: MockMvc,
    private val json: ObjectMapper,
    private val accounts: UserAccountRepository,
    private val invitations: InvitationCodeRepository,
    private val passwords: AccountPasswords,
    private val transactions: CommandTransactions,
    private val seedDemoAccounts: ApplicationRunner,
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

    private fun csrf(session: MockHttpSession? = null): Cookie {
        val request = get("/api/auth/csrf")
        if (session != null) request.session(session)
        val result = mvc.perform(request).andExpect(status().isNoContent).andReturn()
        return requireNotNull(result.response.getCookie("XSRF-TOKEN")).also { assertFalse(it.isHttpOnly) }
    }

    private fun login(email: String, password: String, expected: Int = 200, session: MockHttpSession? = null): MvcResult {
        val token = csrf(session)
        val request = post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(mapOf("email" to email, "password" to password)))
            .cookie(token).header("X-XSRF-TOKEN", token.value)
        if (session != null) request.session(session)
        return mvc.perform(request).andExpect(status().`is`(expected)).andReturn()
    }

    private fun MvcResult.session() = request.getSession(false) as MockHttpSession

    @Test
    fun `sessions use cookies and logout invalidates the session`() {
        val prior = MockHttpSession()
        val oldId = prior.id
        val result = login("HIKER@EXAMPLE.TEST", "CairnDemoHiker26!", session = prior)
        val session = result.session()
        assertNotEquals(oldId, session.id)
        val user = json.readTree(result.response.contentAsString)
        assertEquals("hiker@example.test", user["email"].asText())
        assertTrue(user["hikerId"].isTextual)
        assertEquals(setOf("HIKER"), user["roles"].map { it.asText() }.toSet())
        assertFalse(user.has("passwordHash"))
        assertEquals(0, result.response.getCookie("XSRF-TOKEN")?.maxAge)
        mvc.perform(get("/api/auth/me").session(session))
            .andExpect(status().isOk).andExpect(jsonPath("$.userId").value(user["userId"].asText()))

        mvc.perform(post("/api/auth/logout").session(session))
            .andExpect(status().isForbidden).andExpect(jsonPath("$.code").value("FORBIDDEN"))
        val token = csrf(session)
        mvc.perform(post("/api/auth/logout").session(session).cookie(token).header("X-XSRF-TOKEN", token.value))
            .andExpect(status().isNoContent)
        assertTrue(session.isInvalid)
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized)
    }

    @Test
    fun `unknown accounts and incorrect passwords get the same response`() {
        val incorrect = login("hiker@example.test", "wrong", 401)
        val unknown = login("unknown@example.test", "wrong", 401)
        assertEquals(incorrect.response.contentAsString, unknown.response.contentAsString)
        assertNull(incorrect.request.getSession(false))
        val account = requireNotNull(accounts.findByEmail("hiker@example.test"))
        assertNotEquals("CairnDemoHiker26!", account.passwordHash)
        assertTrue(passwords.matches("CairnDemoHiker26!", account.passwordHash))
        assertNotEquals(passwords.hash("CairnDemoHiker26!"), account.passwordHash)
    }

    @Test
    fun `csrf is required and a form field cannot stand in for the header`() {
        val input = """{"email":"hiker@example.test","password":"CairnDemoHiker26!"}"""
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(input))
            .andExpect(status().isForbidden)
        val token = csrf()
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(input)
            .cookie(token).header("X-XSRF-TOKEN", "invalid"))
            .andExpect(status().isForbidden)
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(input)
            .cookie(token).param("_csrf", token.value))
            .andExpect(status().isForbidden)
    }

    @Test
    fun `invalid login input gets a bad request response`() {
        val token = csrf()
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content("""{"email":"hiker@example.test"}""").cookie(token).header("X-XSRF-TOKEN", token.value))
            .andExpect(status().isBadRequest).andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
    }

    @Test
    fun `public and protected routes follow the account roles`() {
        mvc.perform(get("/api/hikes")).andExpect(status().isOk)
        mvc.perform(get("/api/admin/hikers")).andExpect(status().isUnauthorized)
        mvc.perform(get("/api/me/profile")).andExpect(status().isUnauthorized)

        val hiker = login("hiker@example.test", "CairnDemoHiker26!").session()
        mvc.perform(get("/api/me/profile").session(hiker)).andExpect(status().isOk)
        mvc.perform(get("/api/admin/hikers").session(hiker)).andExpect(status().isForbidden)
        mvc.perform(get("/api/hikes/manage").session(hiker)).andExpect(status().isForbidden)
        val hikerToken = csrf(hiker)
        mvc.perform(post("/api/hikes").session(hiker).cookie(hikerToken).header("X-XSRF-TOKEN", hikerToken.value))
            .andExpect(status().isForbidden)

        val organizer = login("organizer@example.test", "CairnDemoOrganizer26!").session()
        mvc.perform(get("/api/hikes/manage").session(organizer)).andExpect(status().isOk)
        mvc.perform(get("/api/admin/hikers").session(organizer)).andExpect(status().isForbidden)
        val organizerToken = csrf(organizer)
        mvc.perform(post("/api/hikes").session(organizer).cookie(organizerToken).header("X-XSRF-TOKEN", organizerToken.value))
            .andExpect(status().isNoContent)

        val adminLogin = login("admin@example.test", "CairnDemoAdmin26!")
        val admin = adminLogin.session()
        assertTrue(json.readTree(adminLogin.response.contentAsString)["hikerId"].isNull)
        mvc.perform(get("/api/admin/hikers").session(admin)).andExpect(status().isOk)
        mvc.perform(get("/api/hikes/manage").session(admin)).andExpect(status().isOk)
        mvc.perform(get("/api/me/profile").session(admin)).andExpect(status().isForbidden)
    }

    @Test
    fun `updated roles take effect without a new login`() {
        val organizer = login("organizer@example.test", "CairnDemoOrganizer26!").session()
        val account = requireNotNull(accounts.findByEmail("organizer@example.test"))
        try {
            transactions.write { accounts.save(account.copy(roles = setOf("HIKER"))) }
            mvc.perform(get("/api/hikes/manage").session(organizer)).andExpect(status().isForbidden)
            mvc.perform(get("/api/auth/me").session(organizer))
                .andExpect(status().isOk).andExpect(jsonPath("$.roles[0]").value("HIKER"))
        } finally {
            transactions.write { accounts.save(account) }
        }
    }

    @Test
    fun `demo accounts are created once and used invitations stay used`() {
        val admin = requireNotNull(accounts.findByEmail("admin@example.test"))
        val invitation = invitations.all().first { it.code == "CAIRN-DEMO-01" }
        val used = invitation.use(admin.id, Instant.parse("2026-12-07T12:00:00Z"))
        try {
            transactions.write { invitations.save(used) }
            seedDemoAccounts.run(DefaultApplicationArguments())
            assertEquals(admin, accounts.findById(admin.id))
            assertEquals(used, invitations.findById(invitation.id))
            assertEquals(3, accounts.all().size)
            assertEquals(3, invitations.all().size)
        } finally {
            transactions.write { invitations.save(invitation) }
        }
    }
}

// These routes let the security tests check access before the remaining controllers are added.
@TestComponent
@RestController
class SecurityProbeController {
    @GetMapping("/api/hikes", "/api/me/profile", "/api/hikes/manage", "/api/admin/hikers")
    fun read() = ResponseEntity.ok(emptyList<String>())

    @PostMapping("/api/hikes")
    fun create(): ResponseEntity<Void> = ResponseEntity.noContent().build()
}
