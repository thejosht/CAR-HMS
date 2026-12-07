package application.usecases

import application.services.PasswordVerifier
import domain.hikermanagement.HikerRepository
import domain.identityandaccess.UserAccount
import domain.identityandaccess.UserAccountRepository
import java.util.UUID

data class SessionUser(val userId: UUID, val hikerId: UUID?, val name: String, val email: String, val roles: Set<String>)

class AccountAccess(
    private val accounts: UserAccountRepository,
    private val hikers: HikerRepository,
    private val passwords: PasswordVerifier,
) {
    fun login(email: String, password: String): SessionUser? {
        val account = accounts.findByEmail(email.trim())
        if (!passwords.matches(password, account?.passwordHash) || account == null) return null
        return identity(account)
    }

    fun currentUser(userId: UUID): SessionUser? = accounts.findById(userId)?.let(::identity)

    private fun identity(account: UserAccount): SessionUser? {
        val name = if (account.hikerId != null) {
            hikers.findById(account.hikerId)?.profile?.name ?: return null
        } else "Administrator"
        return SessionUser(account.id, account.hikerId, name, account.email, account.roles)
    }
}
