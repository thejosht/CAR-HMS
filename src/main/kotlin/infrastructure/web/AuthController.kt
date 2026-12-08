package infrastructure.web

import application.usecases.AccountAccess
import infrastructure.security.AccountPrincipal
import infrastructure.security.authentication
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.*

data class LoginInput(val email: String, val password: String)

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/auth")
@ConditionalOnProperty(prefix = "carhms", name = ["persistence-enabled"], havingValue = "true", matchIfMissing = true)
class AuthController(
    private val accounts: AccountAccess,
    private val contexts: HttpSessionSecurityContextRepository,
    private val csrfTokens: CookieCsrfTokenRepository,
) {
    @GetMapping("/csrf")
    fun csrf(token: CsrfToken): ResponseEntity<Void> {
        token.token
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/login")
    fun login(@RequestBody input: LoginInput, request: HttpServletRequest, response: HttpServletResponse): ResponseEntity<Any> {
        val user = accounts.login(input.email, input.password)
            ?: return unauthenticated("Invalid email or password.")
        val authentication = user.authentication()
        ChangeSessionIdAuthenticationStrategy().onAuthentication(authentication, request, response)
        val context = SecurityContextHolder.createEmptyContext().apply { this.authentication = authentication }
        SecurityContextHolder.setContext(context)
        contexts.saveContext(context, request, response)
        csrfTokens.saveToken(null, request, response)
        return ResponseEntity.ok(user)
    }

    @GetMapping("/me")
    fun me(authentication: Authentication): ResponseEntity<Any> {
        val principal = authentication.principal as AccountPrincipal
        val user = accounts.currentUser(principal.userId) ?: return unauthenticated("Please log in.")
        return ResponseEntity.ok(user)
    }

    @PostMapping("/logout")
    fun logout(request: HttpServletRequest, response: HttpServletResponse, authentication: Authentication): ResponseEntity<Void> {
        SecurityContextLogoutHandler().logout(request, response, authentication)
        csrfTokens.saveToken(null, request, response)
        return ResponseEntity.noContent().build()
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun invalidInput(): ResponseEntity<Any> =
        ResponseEntity.badRequest().body(mapOf("code" to "INVALID_REQUEST", "message" to "Invalid login details."))

    private fun unauthenticated(message: String): ResponseEntity<Any> =
        ResponseEntity.status(401).body(mapOf("code" to "UNAUTHENTICATED", "message" to message))
}
