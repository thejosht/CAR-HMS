package infrastructure.security

import domain.hikermanagement.*
import domain.identityandaccess.InvitationCode
import domain.identityandaccess.InvitationCodeRepository
import domain.identityandaccess.UserAccount
import domain.identityandaccess.UserAccountRepository
import infrastructure.persistence.CommandTransactions
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["demo-mode", "persistence-enabled"], havingValue = "true")
class DemoAccounts {
    @Bean
    @Order(0)
    fun seedDemoAccounts(
        accounts: UserAccountRepository,
        invitations: InvitationCodeRepository,
        hikers: HikerRepository,
        memberships: MembershipRepository,
        certifications: CertificationRepository,
        passwords: AccountPasswords,
        transactions: CommandTransactions,
        clock: Clock,
    ) = ApplicationRunner {
        transactions.write {
            val today = LocalDate.now(clock)
            val now = clock.instant()
            if (accounts.findByEmail("admin@example.test") == null) {
                accounts.save(UserAccount(UUID.randomUUID(), null, "admin@example.test",
                    passwords.hash("CairnDemoAdmin26!"), setOf("ADMIN")))
            }

            fun createHiker(name: String, email: String, password: String, organizer: Boolean) {
                if (accounts.findByEmail(email) != null) return
                val accountId = UUID.randomUUID()
                val hikerId = UUID.randomUUID()
                val profile = Profile(name, email, "6135550100", "10 Example Street", LocalDate.of(1999, 6, 1),
                    "Demo Contact", "6135550101", if (organizer) "EXPERT" else "INTERMEDIATE")
                hikers.save(Hiker(hikerId, profile, accountId, LiabilityWaiver(true, now)))
                accounts.save(UserAccount(accountId, hikerId, email, passwords.hash(password),
                    if (organizer) setOf("HIKER", "ORGANIZER") else setOf("HIKER")))
                memberships.save(Membership(UUID.randomUUID(), hikerId, "ACTIVE", now))
                if (organizer) {
                    certifications.save(Certification(UUID.randomUUID(), hikerId,
                        CertificationDetails("DEMO-CERT", today.minusDays(1), today.plusYears(1), "VERY_DIFFICULT")))
                }
            }

            createHiker("Demo Organizer", "organizer@example.test", "CairnDemoOrganizer26!", true)
            createHiker("Demo Hiker", "hiker@example.test", "CairnDemoHiker26!", false)
            for (code in listOf("CAIRN-DEMO-01", "CAIRN-DEMO-02", "CAIRN-DEMO-03")) {
                if (invitations.all().none { it.code == code }) {
                    invitations.save(InvitationCode(UUID.randomUUID(), code))
                }
            }
        }
    }
}
