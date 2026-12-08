package infrastructure.config

import com.fasterxml.jackson.databind.ObjectMapper
import infrastructure.persistence.*
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.transaction.PlatformTransactionManager

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "carhms", name = ["persistence-enabled"], havingValue = "true", matchIfMissing = true)
class PersistenceConfig {
    @Bean fun hikers(jdbc: NamedParameterJdbcTemplate) = JdbcHikerRepository(jdbc)
    @Bean fun memberships(jdbc: NamedParameterJdbcTemplate) = JdbcMembershipRepository(jdbc)
    @Bean fun certifications(jdbc: NamedParameterJdbcTemplate) = JdbcCertificationRepository(jdbc)
    @Bean fun accounts(jdbc: NamedParameterJdbcTemplate, json: ObjectMapper) = JdbcUserAccountRepository(jdbc, json)
    @Bean fun invitations(jdbc: NamedParameterJdbcTemplate) = JdbcInvitationCodeRepository(jdbc)
    @Bean fun trails(jdbc: NamedParameterJdbcTemplate) = JdbcTrailRepository(jdbc)
    @Bean fun hikes(jdbc: NamedParameterJdbcTemplate, json: ObjectMapper) = JdbcHikeRepository(jdbc, json)
    @Bean fun signUps(jdbc: NamedParameterJdbcTemplate) = JdbcSignUpRepository(jdbc)
    @Bean fun notifications(jdbc: NamedParameterJdbcTemplate) = JdbcNotificationRepository(jdbc)
    @Bean fun trailUsageReports(jdbc: NamedParameterJdbcTemplate) = JdbcTrailUsageReportRepository(jdbc)

    @Bean fun hikerFactory() = DefaultHikerFactory()
    @Bean fun membershipFactory() = DefaultMembershipFactory()
    @Bean fun certificationFactory() = DefaultCertificationFactory()
    @Bean fun accountFactory() = DefaultUserAccountFactory()
    @Bean fun hikeFactory() = DefaultHikeFactory()
    @Bean fun signUpFactory() = DefaultSignUpFactory()
    @Bean fun notificationFactory() = DefaultNotificationFactory()
    @Bean fun trailUsageReportFactory() = DefaultTrailUsageReportFactory()

    @Bean fun domainEvents(jdbc: NamedParameterJdbcTemplate, json: ObjectMapper, publisher: ApplicationEventPublisher) =
        JdbcDomainEventBus(jdbc, json, publisher)

    @Bean fun commandTransactions(manager: PlatformTransactionManager, jdbc: JdbcTemplate) = CommandTransactions(manager, jdbc)
}
