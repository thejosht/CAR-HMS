package infrastructure.config

import com.fasterxml.jackson.databind.ObjectMapper
import domain.hikermanagement.HikerRepository
import domain.trailinformation.TrailRepository
import infrastructure.external.NccTrailSnapshot
import infrastructure.external.OpenMeteoWeatherService
import infrastructure.external.SmtpEmailService
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.io.Resource
import org.springframework.mail.javamail.JavaMailSenderImpl
import java.time.Clock

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled", "external-services-enabled"], havingValue = "true")
class ExternalServicesConfig {
    @Bean
    fun ncc(
        @Value("\${CARHMS_NCC_SNAPSHOT:classpath:data/ncc-trails.json}") snapshot: Resource,
        json: ObjectMapper, clock: Clock,
    ) = NccTrailSnapshot(snapshot, json, clock)

    @Bean
    fun weather(
        trails: TrailRepository, json: ObjectMapper,
        @Value("\${CARHMS_WEATHER_URL:https://api.open-meteo.com/v1/forecast}") endpoint: String,
    ) = OpenMeteoWeatherService(trails, json, endpoint)

    @Bean
    fun email(
        hikers: HikerRepository,
        @Value("\${CARHMS_SMTP_HOST:127.0.0.1}") host: String,
        @Value("\${CARHMS_SMTP_PORT:1025}") port: Int,
        @Value("\${CARHMS_SMTP_USERNAME:}") username: String,
        @Value("\${CARHMS_SMTP_PASSWORD:}") password: String,
        @Value("\${CARHMS_SMTP_STARTTLS:false}") startTls: Boolean,
        @Value("\${CARHMS_SMTP_FROM:notifications@example.test}") from: String,
    ): SmtpEmailService {
        require(username.isBlank() || startTls) { "SMTP authentication requires STARTTLS." }
        val sender = JavaMailSenderImpl().apply {
            this.host = host
            this.port = port
            this.username = username.takeIf { it.isNotBlank() }
            this.password = password.takeIf { it.isNotBlank() }
            defaultEncoding = "UTF-8"
            javaMailProperties.apply {
                setProperty("mail.smtp.auth", username.isNotBlank().toString())
                setProperty("mail.smtp.starttls.enable", startTls.toString())
                setProperty("mail.smtp.starttls.required", startTls.toString())
                setProperty("mail.smtp.ssl.checkserveridentity", "true")
                setProperty("mail.smtp.connectiontimeout", "3000")
                setProperty("mail.smtp.timeout", "5000")
                setProperty("mail.smtp.writetimeout", "5000")
            }
        }
        return SmtpEmailService(hikers, sender, from)
    }
}
