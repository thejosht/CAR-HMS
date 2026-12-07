package infrastructure

import application.dtos.queries.RegisterHikerRequest
import application.usecases.implementation.CarHmsFacade
import contracts.*
import domain.identityandaccess.InvitationCode
import domain.shared.DomainEvent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.test.context.event.ApplicationEvents
import org.springframework.test.context.event.RecordApplicationEvents
import java.time.LocalDate
import java.util.UUID

@SpringBootTest(
    classes = [CarHmsApplication::class, WiringTestPorts::class],
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = [
        "carhms.domain-enabled=true",
        "carhms.persistence-enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration",
    ],
)
@RecordApplicationEvents
class ApplicationWiringTest @Autowired constructor(
    private val commands: CarHmsFacade,
    private val hikers: StubHikerRepository,
    private val memberships: StubMembershipRepository,
    private val accounts: StubAccountRepository,
    private val invitations: StubInvitationRepository,
) {
    @Test
    fun `registration uses the injected repositories and publishes events`(events: ApplicationEvents) {
        val invitation = InvitationCode(UUID.randomUUID(), "WIRING-TEST")
        invitations.save(invitation)

        val id = commands.registerHiker(
            RegisterHikerRequest(
                invitationCode = invitation.code,
                name = "Alex Martin",
                email = "alex@example.test",
                password = "example-password",
                phone = "6135550101",
                address = "10 Main Street",
                dateOfBirth = LocalDate.of(2000, 5, 10),
                emergencyContactName = "Sam Martin",
                emergencyContactPhone = "6135550102",
                skillLevel = "INTERMEDIATE",
                waiverAccepted = true,
            ),
        )

        val hiker = requireNotNull(hikers.findById(id))
        assertEquals("ACTIVE", memberships.all().single { it.hikerId == id }.status)
        assertEquals(id, accounts.findById(hiker.accountId)?.hikerId)
        assertEquals(hiker.accountId, invitations.findById(invitation.id)?.usedBy)
        assertNotNull(invitations.findById(invitation.id)?.usedAt)
        assertEquals(
            setOf("HikerRegistered", "MembershipActivated", "UserAccountCreated", "InvitationCodeUsed"),
            events.stream(DomainEvent::class.java).map { it.name }.toList().toSet(),
        )
    }
}

@TestConfiguration(proxyBeanMethods = false)
class WiringTestPorts {
    @Bean fun hikers() = StubHikerRepository()
    @Bean fun memberships() = StubMembershipRepository()
    @Bean fun certifications() = StubCertificationRepository()
    @Bean fun hikes() = StubHikeRepository()
    @Bean fun signUps() = StubSignUpRepository()
    @Bean fun accounts() = StubAccountRepository()
    @Bean fun invitations() = StubInvitationRepository()
    @Bean fun notifications() = StubNotificationRepository()
    @Bean fun trails() = StubTrailRepository()
    @Bean fun hikerFactory() = StubHikerFactory()
    @Bean fun membershipFactory() = StubMembershipFactory()
    @Bean fun certificationFactory() = StubCertificationFactory()
    @Bean fun accountFactory() = StubAccountFactory()
    @Bean fun hikeFactory() = StubHikeFactory()
    @Bean fun signUpFactory() = StubSignUpFactory()
    @Bean fun notificationFactory() = StubNotificationFactory()
    @Bean fun sessions() = StubSessionProvider()
    @Bean fun email() = RecordingEmailService()
    @Bean fun weather() = StubWeatherService()
    @Bean fun ncc() = StubNccTrailService()
    @Bean fun passwords() = StubPasswordHasher()
}
