package application.usecases.implementation

import application.dtos.queries.ChangeMembershipStatusRequest
import application.dtos.queries.RecordOrganizerCertificationRequest
import application.dtos.queries.UpdateHikerRequest
import application.services.Session
import application.services.SessionProvider
import application.usecases.UpdateHiker
import domain.hikermanagement.CertificationDetails
import domain.hikermanagement.HikerFacade
import domain.hikermanagement.Profile
import domain.identityandaccess.IdentityFacade
import domain.shared.DomainEvent
import domain.shared.DomainEventBus
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import java.time.Clock
import java.util.UUID

class UpdateHikerHandler(
    private val hikers: HikerFacade,
    private val identity: IdentityFacade,
    private val sessions: SessionProvider,
    private val clock: Clock,
    private val events: DomainEventBus,
) : UpdateHiker {
    private fun signedIn(): Session = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)

    private fun administrator(id: UUID): Session {
        val session = signedIn()
        if (session.role != "ADMIN") throw RequestRejected("an administrator is required", RejectionKind.FORBIDDEN)
        if (session.userId != id) throw RequestRejected("the administrator ID does not match the authenticated caller", RejectionKind.FORBIDDEN)
        return session
    }

    override fun updateHiker(request: UpdateHikerRequest) {
        val caller = signedIn()
        val previous = hikers.requireHiker(request.hikerId)
        if (caller.hikerId != previous.id || caller.userId != previous.accountId) {
            throw RequestRejected("the profile belongs to another hiker", RejectionKind.FORBIDDEN)
        }
        val at = clock.instant()
        val profile = Profile(
            request.name, request.email, request.phone, request.address, request.dateOfBirth,
            request.emergencyContactName, request.emergencyContactPhone, request.skillLevel,
        )
        val updated = hikers.prepareProfileChange(previous.id, profile, at.atZone(clock.zone).toLocalDate())
        val previousAccount = identity.requireAccount(previous.accountId)
        val updatedAccount = identity.prepareEmailChange(previous.accountId, profile.email)

        if (updated != previous) {
            hikers.saveProfile(updated)
        }
        if (updatedAccount != previousAccount) {
            identity.saveAccount(updatedAccount)
        }
        if (updated != previous) {
            events.publish(DomainEvent("HikerUpdated", updated.id, at))
        }
        if (updatedAccount != previousAccount) {
            events.publish(DomainEvent("UserAccountEmailChanged", updatedAccount.id, at))
        }
    }

    override fun changeMembershipStatus(request: ChangeMembershipStatusRequest) {
        administrator(request.administratorId)
        val previous = hikers.requireMembership(request.hikerId)
        val updated = previous.changeStatus(request.membershipStatus)
        if (updated != previous) {
            hikers.saveMembership(updated)
            events.publish(DomainEvent("MembershipStatusChanged", updated.id, clock.instant(), mapOf("previous" to previous.status, "status" to updated.status)))
        }
    }

    override fun recordOrganizerCertification(request: RecordOrganizerCertificationRequest) {
        administrator(request.administratorId)
        val hiker = hikers.requireHiker(request.hikerId)
        val at = clock.instant()
        val details = CertificationDetails(request.certificateNumber, request.issuedOn, request.expiresOn, request.organizerLevel)
        val certification = hikers.prepareCertification(hiker.id, details, at.atZone(clock.zone).toLocalDate())
        val previousAccount = identity.requireAccount(hiker.accountId)
        val updatedAccount = previousAccount.approveOrganizer()

        hikers.saveCertification(certification)
        if (updatedAccount != previousAccount) {
            identity.saveAccount(updatedAccount)
        }
        events.publish(DomainEvent("CertificationRecorded", certification.id, at, mapOf("hikerId" to hiker.id.toString())))
        if (updatedAccount != previousAccount) {
            events.publish(DomainEvent("OrganizerApproved", updatedAccount.id, at, mapOf("hikerId" to hiker.id.toString())))
        }
    }
}
