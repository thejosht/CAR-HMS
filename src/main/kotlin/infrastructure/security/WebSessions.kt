package infrastructure.security

import application.services.Session
import application.services.SessionProvider
import application.usecases.AccountAccess
import application.usecases.SessionUser
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.web.filter.OncePerRequestFilter
import java.io.Serializable
import java.util.UUID

data class AccountPrincipal(val userId: UUID, val hikerId: UUID?) : Serializable

fun SessionUser.authentication() = UsernamePasswordAuthenticationToken.authenticated(
    AccountPrincipal(userId, hikerId), null, roles.map { SimpleGrantedAuthority("ROLE_$it") },
)

class WebSessionProvider : SessionProvider {
    private val systemIdentity = Session(UUID.nameUUIDFromBytes("carhms-system-task".toByteArray(Charsets.UTF_8)), null, "SYSTEM_TASK")
    private val taskSession = ThreadLocal<Session>()

    internal fun <T> asSystem(action: () -> T): T {
        val previous = taskSession.get()
        taskSession.set(systemIdentity)
        return try {
            action()
        } finally {
            if (previous == null) taskSession.remove() else taskSession.set(previous)
        }
    }

    override fun current(): Session? {
        taskSession.get()?.let { return it }
        val authentication = SecurityContextHolder.getContext().authentication ?: return null
        val principal = authentication.principal as? AccountPrincipal ?: return null
        val roles = authentication.authorities.map { it.authority }.toSet()
        val role = listOf("ADMIN", "ORGANIZER", "HIKER").firstOrNull { "ROLE_$it" in roles } ?: return null
        return Session(principal.userId, principal.hikerId, role)
    }
}

class RefreshAccountFilter(
    private val accounts: AccountAccess,
    private val contexts: SecurityContextRepository,
) : OncePerRequestFilter() {
    override fun doFilterInternal(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain) {
        val context = SecurityContextHolder.getContext()
        val principal = context.authentication?.principal as? AccountPrincipal
        if (principal != null) {
            val identity = accounts.currentUser(principal.userId)
            if (identity == null) {
                request.getSession(false)?.invalidate()
                SecurityContextHolder.clearContext()
                contexts.saveContext(SecurityContextHolder.createEmptyContext(), request, response)
            } else {
                SecurityContextHolder.setContext(SecurityContextHolder.createEmptyContext().apply {
                    authentication = identity.authentication()
                })
            }
        }
        chain.doFilter(request, response)
    }
}
