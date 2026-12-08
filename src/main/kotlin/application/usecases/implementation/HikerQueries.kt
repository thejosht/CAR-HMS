package application.usecases.implementation

import application.dtos.queries.AdminHikerView
import application.dtos.queries.CertificationView
import application.dtos.queries.HikerProfileView
import application.services.SessionProvider
import domain.hikermanagement.HikerFacade
import domain.identityandaccess.IdentityFacade
import domain.shared.RejectionKind
import domain.shared.RequestRejected
import java.util.UUID

class HikerQueries(
    private val hikers: HikerFacade,
    private val identity: IdentityFacade,
    private val sessions: SessionProvider,
) {
    fun myProfile(): HikerProfileView {
        val caller = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)
        val id = caller.hikerId?.takeIf { caller.role in setOf("HIKER", "ORGANIZER") }
            ?: throw RequestRejected("a hiker account is required", RejectionKind.FORBIDDEN)
        val hiker = hikers.requireHiker(id)
        if (hiker.accountId != caller.userId) throw RequestRejected("the profile belongs to another hiker", RejectionKind.FORBIDDEN)
        val p = hiker.profile
        return HikerProfileView(
            id, p.name, p.email, p.phone, p.address, p.dateOfBirth, p.emergencyContactName,
            p.emergencyContactPhone, p.skillLevel, hikers.requireMembership(id).status,
            identity.requireAccount(hiker.accountId).roles, certifications(id),
            hiker.waiver.accepted, hiker.waiver.guardianName,
        )
    }

    fun adminHikers(): List<AdminHikerView> {
        val caller = sessions.current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)
        if (caller.role != "ADMIN") throw RequestRejected("an administrator is required", RejectionKind.FORBIDDEN)
        return hikers.allHikers().map { hiker ->
            AdminHikerView(hiker.id, hiker.profile.name, hiker.profile.email, hikers.requireMembership(hiker.id).status,
                identity.requireAccount(hiker.accountId).roles, certifications(hiker.id))
        }.sortedWith(compareBy<AdminHikerView> { it.name.lowercase() }.thenBy { it.hikerId })
    }

    private fun certifications(id: UUID) = hikers.certificationsFor(id).map {
        val d = it.details
        CertificationView(d.number, d.issuedOn, d.expiresOn, d.organizerLevel)
    }.sortedByDescending { it.expiresOn }
}
