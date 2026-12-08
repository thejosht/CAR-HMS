package infrastructure.persistence

import domain.hikemanagement.*
import domain.hikermanagement.*
import domain.identityandaccess.*
import domain.notifications.*
import domain.trailinformation.Trail
import domain.trailusagereporting.*
import java.time.Instant
import java.util.UUID

class DefaultHikerFactory : HikerFactory {
    override fun create(profile: Profile, accountId: UUID, waiver: LiabilityWaiver) = Hiker(UUID.randomUUID(), profile, accountId, waiver)
}

class DefaultMembershipFactory : MembershipFactory {
    override fun create(hikerId: UUID, activatedAt: Instant) = Membership(UUID.randomUUID(), hikerId, "ACTIVE", activatedAt)
}

class DefaultCertificationFactory : CertificationFactory {
    override fun create(hikerId: UUID, details: CertificationDetails) = Certification(UUID.randomUUID(), hikerId, details)
}

class DefaultUserAccountFactory : UserAccountFactory {
    override fun create(accountId: UUID, hikerId: UUID, email: String, passwordHash: String) =
        UserAccount(accountId, hikerId, email, passwordHash, setOf("HIKER"))
}

class DefaultHikeFactory : HikeFactory {
    override fun create(details: HikeDetails, trail: Trail, organizerId: UUID) =
        Hike(UUID.randomUUID(), details, trail.id, trail.name, trail.difficulty, trail.meetingPoint, organizerId, "OPEN")
}

class DefaultSignUpFactory : SignUpFactory {
    override fun create(hikeId: UUID, hikerId: UUID, status: String, at: Instant, waitlistPosition: Int?) =
        SignUp(UUID.randomUUID(), hikeId, hikerId, status, at, waitlistPosition)
}

class DefaultNotificationFactory : NotificationFactory {
    override fun create(recipientId: UUID, hikeId: UUID?, type: String, subject: String, body: String, at: Instant, warning: String?) =
        Notification(UUID.randomUUID(), recipientId, hikeId, type, subject, body, null, warning, createdAt = at)
}

class DefaultTrailUsageReportFactory : TrailUsageReportFactory {
    override fun create(trailId: String, period: UsagePeriod, statistics: UsageStatistics, generatedBy: UUID) =
        TrailUsageReport(UUID.randomUUID(), trailId, period, statistics, generatedBy)
}
