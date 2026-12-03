package domain.identityandaccess

import domain.shared.Repository
import java.time.Instant
import java.util.UUID

data class UserAccount(val id: UUID, val hikerId: UUID, val email: String, val passwordHash: String, val roles: Set<String>)
data class InvitationCode(val id: UUID, val code: String, val usedBy: UUID? = null, val usedAt: Instant? = null)
interface UserAccountRepository : Repository<UserAccount>
interface InvitationCodeRepository : Repository<InvitationCode>
interface UserAccountFactory { fun create(hikerId: UUID, email: String, passwordHash: String): UserAccount }
class IdentityFacade(
    private val accounts: UserAccountRepository,
    private val invitations: InvitationCodeRepository,
    private val accountFactory: UserAccountFactory,
)
