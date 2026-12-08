package application.services

import domain.notifications.Notification
import domain.trailinformation.Trail
import java.time.LocalDate
import java.util.UUID

data class Session(val userId: UUID, val hikerId: UUID?, val role: String)
interface SessionProvider { fun current(): Session? }
interface EmailService { fun send(notification: Notification) }
interface WeatherService { fun forecast(trailId: String, date: LocalDate): String? }
interface NccTrailService {
    fun findTrail(trailId: String): Trail?
    fun findTrail(trailId: String, date: LocalDate): Trail? = findTrail(trailId)
    fun listTrails(): List<Trail>
}
class ExternalServiceUnavailable(service: String) : RuntimeException("$service is unavailable")
interface PasswordHasher { fun hash(password: String): String }

interface PasswordVerifier { fun matches(password: String, hash: String?): Boolean }
