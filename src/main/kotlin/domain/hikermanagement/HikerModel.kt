package domain.hikermanagement

import domain.shared.Repository
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class ContactInfo(val email: String, val phone: String, val address: String) {
    fun validate(reason: String) {
        if (listOf(email, phone, address).any(String::isBlank) || !email.matches(Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))) {
            throw RequestRejected(reason)
        }
    }
}

data class EmergencyContact(val name: String, val phone: String) {
    fun validate(reason: String) {
        if (name.isBlank() || phone.isBlank()) throw RequestRejected(reason)
    }
}

data class Profile(
    val name: String, val contact: ContactInfo, val dateOfBirth: LocalDate,
    val emergencyContact: EmergencyContact, val skillLevel: String,
) {
    constructor(name: String, email: String, phone: String, address: String, dateOfBirth: LocalDate,
                emergencyContactName: String, emergencyContactPhone: String, skillLevel: String) :
        this(name, ContactInfo(email, phone, address), dateOfBirth, EmergencyContact(emergencyContactName, emergencyContactPhone), skillLevel)

    val email: String get() = contact.email
    val phone: String get() = contact.phone
    val address: String get() = contact.address
    val emergencyContactName: String get() = emergencyContact.name
    val emergencyContactPhone: String get() = emergencyContact.phone

    fun validate(today: LocalDate, reason: String) {
        contact.validate(reason)
        emergencyContact.validate(reason)
        if (name.isBlank() || dateOfBirth.isAfter(today) || skillLevel !in SkillLevel.entries.map { it.name }) {
            throw RequestRejected(reason)
        }
    }
}

enum class SkillLevel { BEGINNER, INTERMEDIATE, ADVANCED, EXPERT }
enum class MembershipStatus { ACTIVE, EXPIRED, SUSPENDED }
enum class OrganizerLevel { EASY, MODERATE, DIFFICULT, VERY_DIFFICULT }

data class LiabilityWaiver(val accepted: Boolean, val acceptedAt: Instant?, val guardianName: String? = null) {
    fun validate(dateOfBirth: LocalDate, today: LocalDate) {
        if (dateOfBirth.plusYears(18).isAfter(today)) {
            if (!accepted || guardianName.isNullOrBlank()) throw RequestRejected("guardian consent is incomplete")
        } else if (!accepted) throw RequestRejected("the waiver has not been accepted")
    }
}

data class Hiker(val id: UUID, val profile: Profile, val accountId: UUID, val waiver: LiabilityWaiver) {
    fun updateProfile(updated: Profile, today: LocalDate): Hiker {
        updated.validate(today, "the personal details are invalid")
        if (updated.dateOfBirth.plusYears(18).isAfter(today) && (!waiver.accepted || waiver.guardianName.isNullOrBlank())) {
            throw RequestRejected("the personal details are invalid")
        }
        return copy(profile = updated)
    }
}

data class Membership(val id: UUID, val hikerId: UUID, val status: String, val activatedAt: Instant) {
    fun changeStatus(updated: String): Membership {
        if (updated !in MembershipStatus.entries.map { it.name }) throw RequestRejected("the membership status is invalid")
        return copy(status = updated)
    }
}

data class CertificationDetails(val number: String, val issuedOn: LocalDate, val expiresOn: LocalDate, val organizerLevel: String) {
    fun validate(today: LocalDate) {
        if (number.isBlank() || issuedOn.isAfter(today) || expiresOn.isBefore(today) ||
            expiresOn.isBefore(issuedOn) || organizerLevel !in OrganizerLevel.entries.map { it.name }
        ) throw RequestRejected("the certification details are invalid")
    }
}
data class Certification(val id: UUID, val hikerId: UUID, val details: CertificationDetails)

interface HikerRepository : Repository<Hiker>
interface MembershipRepository : Repository<Membership>
interface CertificationRepository : Repository<Certification>
interface HikerFactory { fun create(profile: Profile, accountId: UUID, waiver: LiabilityWaiver): Hiker }
interface MembershipFactory { fun create(hikerId: UUID, activatedAt: Instant): Membership }
interface CertificationFactory { fun create(hikerId: UUID, details: CertificationDetails): Certification }

class HikerFacade(
    private val hikers: HikerRepository,
    private val memberships: MembershipRepository,
    private val certifications: CertificationRepository,
    private val hikerFactory: HikerFactory,
    private val membershipFactory: MembershipFactory,
    private val certificationFactory: CertificationFactory,
) {
    data class Registration(val hiker: Hiker, val membership: Membership)

    fun requireHiker(id: UUID): Hiker = hikers.findById(id) ?: throw RequestRejected("the hiker does not exist", RejectionKind.NOT_FOUND)

    fun checkEmailAvailable(email: String, except: UUID? = null) {
        if (hikers.all().any { it.id != except && it.profile.email.equals(email, ignoreCase = true) }) {
            throw RequestRejected("the email address is already in use", RejectionKind.CONFLICT)
        }
    }

    fun prepareRegistration(profile: Profile, accountId: UUID, waiver: LiabilityWaiver, today: LocalDate, at: Instant): Registration {
        profile.validate(today, "the registration details are invalid")
        waiver.validate(profile.dateOfBirth, today)
        checkEmailAvailable(profile.email)
        val hiker = hikerFactory.create(profile, accountId, waiver)
        return Registration(hiker, membershipFactory.create(hiker.id, at))
    }

    fun saveRegistration(registration: Registration) {
        hikers.save(registration.hiker)
        memberships.save(registration.membership)
    }

    fun prepareProfileChange(hikerId: UUID, profile: Profile, today: LocalDate): Hiker {
        val updated = requireHiker(hikerId).updateProfile(profile, today)
        checkEmailAvailable(profile.email, hikerId)
        return updated
    }

    fun saveProfile(hiker: Hiker) { hikers.save(hiker) }

    fun allHikers(): List<Hiker> = hikers.all()
    fun certificationsFor(hikerId: UUID): List<Certification> = certifications.all().filter { it.hikerId == hikerId }
    fun findMembership(hikerId: UUID): Membership? = memberships.all().singleOrNull { it.hikerId == hikerId }

    fun requireMembership(hikerId: UUID): Membership {
        requireHiker(hikerId)
        return findMembership(hikerId)
            ?: throw RequestRejected("the membership does not exist", RejectionKind.NOT_FOUND)
    }

    fun saveMembership(membership: Membership) { memberships.save(membership) }

    fun prepareCertification(hikerId: UUID, details: CertificationDetails, today: LocalDate): Certification {
        requireHiker(hikerId)
        details.validate(today)
        return certificationFactory.create(hikerId, details)
    }

    fun saveCertification(certification: Certification) { certifications.save(certification) }

    fun findHiker(id: UUID): Hiker? = hikers.findById(id)

    fun checkHikeDifficulty(hikerId: UUID, difficultyRank: Int) {
        val hiker = requireHiker(hikerId)
        if (difficultyRank > SkillLevel.valueOf(hiker.profile.skillLevel).ordinal + 1) {
            throw RequestRejected("the hike is too difficult")
        }
    }

    fun checkOrganizerCertification(hikerId: UUID, date: LocalDate, difficultyRank: Int) {
        requireHiker(hikerId)
        val qualified = certifications.all().any { certification ->
            val details = certification.details
            certification.hikerId == hikerId && !date.isBefore(details.issuedOn) && !date.isAfter(details.expiresOn) &&
                OrganizerLevel.entries.indexOfFirst { it.name == details.organizerLevel } >= difficultyRank
        }
        if (!qualified) throw RequestRejected("the organizer has no suitable certification for the hike date", RejectionKind.CONFLICT)
    }
}
