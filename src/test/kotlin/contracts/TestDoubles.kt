package contracts

import application.services.*
import domain.hikemanagement.*
import domain.hikermanagement.*
import domain.identityandaccess.*
import domain.notifications.*
import domain.shared.*
import domain.trailinformation.*
import java.time.*
import java.util.UUID

open class MemoryRepository<T>(private val idOf: (T) -> UUID) : Repository<T> {
    val entries = linkedMapOf<UUID, T>()
    override fun findById(id: UUID): T? = entries[id]
    override fun all(): List<T> = entries.values.toList()
    override fun save(entity: T) { entries[idOf(entity)] = entity }
}
class StubHikerRepository : MemoryRepository<Hiker>({ it.id }), HikerRepository
class StubMembershipRepository : MemoryRepository<Membership>({ it.id }), MembershipRepository
class StubCertificationRepository : MemoryRepository<Certification>({ it.id }), CertificationRepository
class StubHikeRepository : MemoryRepository<Hike>({ it.id }), HikeRepository
class StubSignUpRepository : MemoryRepository<SignUp>({ it.id }), SignUpRepository
class StubAccountRepository : MemoryRepository<UserAccount>({ it.id }), UserAccountRepository
class StubInvitationRepository : MemoryRepository<InvitationCode>({ it.id }), InvitationCodeRepository
class StubNotificationRepository : MemoryRepository<Notification>({ it.id }), NotificationRepository
class StubTrailRepository : TrailRepository {
    val entries = linkedMapOf<String, Trail>()
    override fun findById(id: String): Trail? = entries[id]
    override fun save(trail: Trail) { entries[trail.id] = trail }
    override fun all(): List<Trail> = entries.values.toList()
}
class StubSessionProvider : SessionProvider {
    var session: Session? = null
    override fun current() = session
}
class RecordingEmailService : EmailService {
    val sent = mutableListOf<Notification>()
    var available = true
    override fun send(notification: Notification) {
        if (!available) throw ExternalServiceUnavailable("Email")
        sent.add(notification)
    }
}
class RecordingEventBus : DomainEventBus {
    val published = mutableListOf<DomainEvent>()
    override fun publish(event: DomainEvent) { published.add(event) }
}
class StubWeatherService : WeatherService {
    var available = true
    var forecast: String? = "clear"
    val requests = mutableListOf<Pair<String, LocalDate>>()
    override fun forecast(trailId: String, date: LocalDate): String? {
        requests.add(trailId to date)
        if (!available) throw ExternalServiceUnavailable("Weather")
        return forecast
    }
}
class StubNccTrailService : NccTrailService {
    var available = true
    val trails = linkedMapOf<String, Trail>()
    override fun listTrails(): List<Trail> {
        if (!available) throw ExternalServiceUnavailable("NCC")
        return trails.values.toList()
    }
    override fun findTrail(trailId: String): Trail? {
        if (!available) throw ExternalServiceUnavailable("NCC")
        return trails[trailId]
    }
}
class StubPasswordHasher : PasswordHasher {
    override fun hash(password: String) = "test-hash:$password"
}
class TestClock : Clock() {
    var time: Instant = Instant.parse("2026-10-18T13:00:00Z")
    var localZone: ZoneId = ZoneId.of("America/Toronto")
    override fun getZone(): ZoneId = localZone
    override fun withZone(zone: ZoneId): Clock = fixed(time, zone)
    override fun instant(): Instant = time
}
class StubHikerFactory : HikerFactory {
    override fun create(profile: Profile, accountId: UUID, waiver: LiabilityWaiver) = Hiker(UUID.randomUUID(), profile, accountId, waiver)
}
class StubMembershipFactory : MembershipFactory {
    override fun create(hikerId: UUID, activatedAt: Instant) = Membership(UUID.randomUUID(), hikerId, "ACTIVE", activatedAt)
}
class StubCertificationFactory : CertificationFactory {
    override fun create(hikerId: UUID, details: CertificationDetails) = Certification(UUID.randomUUID(), hikerId, details)
}
class StubAccountFactory : UserAccountFactory {
    override fun create(accountId: UUID, hikerId: UUID, email: String, passwordHash: String) = UserAccount(accountId, hikerId, email, passwordHash, setOf("HIKER"))
}
class StubHikeFactory : HikeFactory {
    override fun create(details: HikeDetails, trail: Trail, organizerId: UUID) = Hike(
        UUID.randomUUID(), details, trail.id, trail.name, trail.difficulty, trail.meetingPoint, organizerId, "OPEN",
    )
}
class StubSignUpFactory : SignUpFactory {
    override fun create(hikeId: UUID, hikerId: UUID, status: String, at: Instant, waitlistPosition: Int?) =
        SignUp(UUID.randomUUID(), hikeId, hikerId, status, at, waitlistPosition)
}
class StubNotificationFactory : NotificationFactory {
    override fun create(recipientId: UUID, hikeId: UUID?, type: String, subject: String, body: String, at: Instant, warning: String?) =
        Notification(UUID.randomUUID(), recipientId, hikeId, type, subject, body, null, warning, createdAt = at)
}
