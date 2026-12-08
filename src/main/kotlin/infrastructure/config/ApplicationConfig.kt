package infrastructure.config

import application.services.*
import application.usecases.implementation.CarHmsFacade
import domain.hikemanagement.*
import domain.hikermanagement.*
import domain.identityandaccess.*
import domain.notifications.*
import domain.shared.DomainEvent
import domain.shared.DomainEventBus
import domain.trailinformation.*
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.ZoneId

@Configuration(proxyBeanMethods = false)
class ApplicationConfig {
    @Bean
    fun clock(): Clock = Clock.system(ZoneId.of("America/Toronto"))

    @Bean
    @ConditionalOnProperty(prefix = "carhms", name = ["persistence-enabled"], havingValue = "false")
    fun domainEventBus(publisher: ApplicationEventPublisher): DomainEventBus = object : DomainEventBus {
        override fun publish(event: DomainEvent) {
            publisher.publishEvent(event)
        }
    }
}

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled"], havingValue = "true")
class DomainConfig {
    @Bean
    fun hikerFacade(
        hikers: HikerRepository,
        memberships: MembershipRepository,
        certifications: CertificationRepository,
        hikerFactory: HikerFactory,
        membershipFactory: MembershipFactory,
        certificationFactory: CertificationFactory,
    ) = HikerFacade(hikers, memberships, certifications, hikerFactory, membershipFactory, certificationFactory)

    @Bean
    fun hikeFacade(
        hikes: HikeRepository,
        signUps: SignUpRepository,
        hikeFactory: HikeFactory,
        signUpFactory: SignUpFactory,
    ) = HikeFacade(hikes, signUps, hikeFactory, signUpFactory)

    @Bean
    fun identityFacade(
        accounts: UserAccountRepository,
        invitations: InvitationCodeRepository,
        accountFactory: UserAccountFactory,
    ) = IdentityFacade(accounts, invitations, accountFactory)

    @Bean
    fun trailFacade(trails: TrailRepository) = TrailFacade(trails)

    @Bean
    fun notificationFacade(notifications: NotificationRepository, factory: NotificationFactory) =
        NotificationFacade(notifications, factory)

    @Bean
    fun carHmsFacade(
        hikers: HikerFacade,
        hikes: HikeFacade,
        identity: IdentityFacade,
        trails: TrailFacade,
        notifications: NotificationFacade,
        sessions: SessionProvider,
        clock: Clock,
        email: EmailService,
        weather: WeatherService,
        ncc: NccTrailService,
        passwords: PasswordHasher,
        events: DomainEventBus,
    ) = CarHmsFacade(hikers, hikes, identity, trails, notifications, sessions, clock, email, weather, ncc, passwords, events)
}
