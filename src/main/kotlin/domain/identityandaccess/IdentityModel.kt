package domain.identityandaccess

import domain.shared.Repository
import domain.shared.RequestRejected
import domain.shared.RejectionKind
import java.time.Instant
import java.util.UUID

data class UserAccount(val id: UUID, val hikerId: UUID?, val email: String, val passwordHash: String, val roles: Set<String>) {
    fun changeEmail(updated: String) = copy(email = updated)
    fun approveOrganizer() = copy(roles = roles + "ORGANIZER")
}

data class InvitationCode(val id: UUID, val code: String, val usedBy: UUID? = null, val usedAt: Instant? = null) {
    fun use(accountId: UUID, at: Instant): InvitationCode {
        if (usedBy != null || usedAt != null) throw RequestRejected("the invitation code is unavailable")
        return copy(usedBy = accountId, usedAt = at)
    }
}
interface UserAccountRepository : Repository<UserAccount> {
    fun findByEmail(email: String): UserAccount? = all().singleOrNull { it.email.equals(email, ignoreCase = true) }
}
interface InvitationCodeRepository : Repository<InvitationCode>
interface UserAccountFactory { fun create(accountId: UUID, hikerId: UUID, email: String, passwordHash: String): UserAccount }
class IdentityFacade(
    private val accounts: UserAccountRepository,
    private val invitations: InvitationCodeRepository,
    private val accountFactory: UserAccountFactory,
) {
    data class Registration(val account: UserAccount, val invitation: InvitationCode)

    fun requireUnusedInvitation(code: String): InvitationCode {
        val invitation = invitations.all().singleOrNull { it.code == code }
            ?: throw RequestRejected("the invitation code is unavailable")
        if (invitation.usedBy != null || invitation.usedAt != null) throw RequestRejected("the invitation code is unavailable")
        return invitation
    }

    fun checkEmailAvailable(email: String, except: UUID? = null) {
        if (accounts.findByEmail(email)?.let { it.id != except } == true) {
            throw RequestRejected("the email address is already in use", RejectionKind.CONFLICT)
        }
    }

    fun requireAccount(id: UUID): UserAccount = accounts.findById(id) ?: throw RequestRejected("the account does not exist", RejectionKind.NOT_FOUND)

    fun prepareRegistration(accountId: UUID, hikerId: UUID, email: String, passwordHash: String, invitation: InvitationCode, at: Instant): Registration {
        checkEmailAvailable(email)
        val account = accountFactory.create(accountId, hikerId, email, passwordHash)
        return Registration(account, invitation.use(account.id, at))
    }

    fun saveRegistration(registration: Registration) {
        accounts.save(registration.account)
        invitations.save(registration.invitation)
    }

    fun prepareEmailChange(accountId: UUID, email: String): UserAccount {
        checkEmailAvailable(email, accountId)
        return requireAccount(accountId).changeEmail(email)
    }

    fun saveAccount(account: UserAccount) { accounts.save(account) }
}
