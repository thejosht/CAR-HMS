package application.usecases.implementation

import application.dtos.queries.RegisterHikerRequest
import application.services.PasswordHasher
import application.usecases.RegisterHiker
import domain.hikermanagement.HikerFacade
import domain.hikermanagement.Profile
import domain.hikermanagement.LiabilityWaiver
import domain.identityandaccess.IdentityFacade
import domain.shared.DomainEvent
import domain.shared.DomainEventBus
import domain.shared.RequestRejected
import java.time.Clock
import java.util.UUID

class RegisterHikerHandler(
    private val hikers: HikerFacade,
    private val identity: IdentityFacade,
    private val clock: Clock,
    private val passwords: PasswordHasher,
    private val events: DomainEventBus,
) : RegisterHiker {
    override fun registerHiker(request: RegisterHikerRequest): UUID {
        val invitation = identity.requireUnusedInvitation(request.invitationCode)
        if (request.password.isBlank()) throw RequestRejected("the registration details are invalid")
        val at = clock.instant()
        val profile = Profile(
            request.name, request.email, request.phone, request.address, request.dateOfBirth,
            request.emergencyContactName, request.emergencyContactPhone, request.skillLevel,
        )
        val waiver = LiabilityWaiver(request.waiverAccepted, at.takeIf { request.waiverAccepted }, request.legalGuardianName)
        val registration = hikers.prepareRegistration(profile, UUID.randomUUID(), waiver, at.atZone(clock.zone).toLocalDate(), at)
        identity.checkEmailAvailable(profile.email)
        val account = identity.prepareRegistration(
            registration.hiker.accountId, registration.hiker.id, profile.email,
            passwords.hash(request.password), invitation, at,
        )

        hikers.saveRegistration(registration)
        identity.saveRegistration(account)
        events.publish(DomainEvent("HikerRegistered", registration.hiker.id, at))
        events.publish(DomainEvent("MembershipActivated", registration.membership.id, at, mapOf("hikerId" to registration.hiker.id.toString())))
        events.publish(DomainEvent("UserAccountCreated", account.account.id, at, mapOf("hikerId" to registration.hiker.id.toString())))
        events.publish(DomainEvent("InvitationCodeUsed", account.invitation.id, at, mapOf("accountId" to account.account.id.toString())))
        return registration.hiker.id
    }
}
