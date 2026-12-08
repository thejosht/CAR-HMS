package infrastructure.config

import application.usecases.implementation.CarHmsFacade
import infrastructure.persistence.CommandTransactions
import infrastructure.scheduling.AutomaticHikeTasks
import infrastructure.scheduling.HikeTasks
import infrastructure.security.WebSessionProvider
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.annotation.EnableScheduling
import java.time.Clock

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled"], havingValue = "true")
class HikeTasksConfig {
    @Bean
    fun hikeTasks(commands: CarHmsFacade, transactions: CommandTransactions, sessions: WebSessionProvider, clock: Clock) =
        HikeTasks(commands, transactions, sessions, clock)
}

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled", "scheduling-enabled"], havingValue = "true")
class SchedulingConfig {
    @Bean
    fun automaticHikeTasks(tasks: HikeTasks) = AutomaticHikeTasks(tasks)
}
