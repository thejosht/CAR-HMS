package domain.hikermanagement

import domain.shared.Repository
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class Profile(
    val name: String, val email: String, val phone: String, val address: String,
    val dateOfBirth: LocalDate, val emergencyContactName: String,
    val emergencyContactPhone: String, val skillLevel: String,
)
data class Waiver(val accepted: Boolean, val acceptedAt: Instant?, val guardianName: String? = null)
data class Hiker(val id: UUID, val profile: Profile, val accountId: UUID, val waiver: Waiver)
data class Membership(val id: UUID, val hikerId: UUID, val status: String, val activatedAt: Instant)
data class CertificationDetails(val number: String, val issuedOn: LocalDate, val expiresOn: LocalDate, val organizerLevel: String)
data class Certification(val id: UUID, val hikerId: UUID, val details: CertificationDetails)

interface HikerRepository : Repository<Hiker>
interface MembershipRepository : Repository<Membership>
interface CertificationRepository : Repository<Certification>
interface HikerFactory { fun create(profile: Profile, accountId: UUID, waiver: Waiver): Hiker }
interface MembershipFactory { fun create(hikerId: UUID, activatedAt: Instant): Membership }
interface CertificationFactory { fun create(hikerId: UUID, details: CertificationDetails): Certification }

class HikerFacade(
    private val hikers: HikerRepository,
    private val memberships: MembershipRepository,
    private val certifications: CertificationRepository,
    private val hikerFactory: HikerFactory,
    private val membershipFactory: MembershipFactory,
    private val certificationFactory: CertificationFactory,
)
