package infrastructure.config

import application.usecases.AccountAccess
import com.fasterxml.jackson.databind.ObjectMapper
import domain.hikermanagement.HikerRepository
import domain.identityandaccess.UserAccountRepository
import infrastructure.security.AccountPasswords
import infrastructure.security.RefreshAccountFilter
import infrastructure.security.WebSessionProvider
import jakarta.servlet.DispatcherType
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.Customizer
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.context.SecurityContextHolderFilter
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler
import jakarta.servlet.http.HttpServletRequest

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["persistence-enabled"], havingValue = "true", matchIfMissing = true)
class SecurityConfig {
    @Bean fun passwords() = AccountPasswords()
    @Bean fun sessions() = WebSessionProvider()
    @Bean fun accountAccess(accounts: UserAccountRepository, hikers: HikerRepository, passwords: AccountPasswords) =
        AccountAccess(accounts, hikers, passwords)

    @Bean fun contexts() = HttpSessionSecurityContextRepository().apply {
        setDisableUrlRewriting(true)
    }

    @Bean
    fun csrfTokens(@Value("\${CARHMS_SECURE_COOKIES:false}") secure: Boolean) =
        CookieCsrfTokenRepository.withHttpOnlyFalse().apply {
            setCookiePath("/")
            setCookieCustomizer { it.sameSite("Strict").secure(secure) }
        }

    @Bean
    fun security(
        http: HttpSecurity,
        accounts: AccountAccess,
        contexts: HttpSessionSecurityContextRepository,
        csrfTokens: CookieCsrfTokenRepository,
        json: ObjectMapper,
    ): SecurityFilterChain {
        http
            .cors(Customizer.withDefaults()) // <--- ADD THIS LINE
            .securityContext { it.securityContextRepository(contexts).requireExplicitSave(true) }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED) }
            .requestCache { it.disable() }
            .formLogin { it.disable() }
            .httpBasic { it.disable() }
            .logout { it.disable() }
            .csrf {
                it.csrfTokenRepository(csrfTokens)
                // Angular sends the cookie value in a header, not a form field.
                it.csrfTokenRequestHandler(object : CsrfTokenRequestAttributeHandler() {
                    override fun resolveCsrfTokenValue(request: HttpServletRequest, csrfToken: CsrfToken): String? =
                        request.getHeader(csrfToken.headerName)
                })
            }
            .exceptionHandling {
                it.authenticationEntryPoint { _, response, _ -> error(response, json, 401, "UNAUTHENTICATED", "Please log in.") }
                it.accessDeniedHandler { _, response, _ -> error(response, json, 403, "FORBIDDEN", "This action is not allowed.") }
            }
            .addFilterAfter(RefreshAccountFilter(accounts, contexts), SecurityContextHolderFilter::class.java)
            .authorizeHttpRequests {
                it.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                it.requestMatchers(HttpMethod.GET, "/actuator/health", "/api/auth/csrf", "/api/hikes").permitAll()
                it.requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/hikers").anonymous()
                it.requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                it.requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                it.requestMatchers("/api/admin/**").hasRole("ADMIN")
                
                // CHANGED: Allow HIKER to see the trails list
                it.requestMatchers(HttpMethod.GET, "/api/trails").hasAnyRole("HIKER", "ORGANIZER", "ADMIN")
                // CHANGED: Separate rule for manage page (Organizer/Admin only)
                it.requestMatchers(HttpMethod.GET, "/api/hikes/manage").hasAnyRole("ORGANIZER", "ADMIN")
                
                it.requestMatchers(HttpMethod.POST, "/api/hikes").hasRole("ORGANIZER")
                it.requestMatchers(HttpMethod.POST, "/api/hikes/*/cancel").hasAnyRole("ORGANIZER", "ADMIN")
                it.requestMatchers("/api/me/**").hasAnyRole("HIKER", "ORGANIZER")
                it.requestMatchers(HttpMethod.POST, "/api/hikes/*/registrations", "/api/registrations/*/cancel").hasAnyRole("HIKER", "ORGANIZER")
                it.anyRequest().denyAll()
            }
        return http.build()
    }

    private fun error(response: HttpServletResponse, json: ObjectMapper, status: Int, code: String, message: String) {
        response.status = status
        response.contentType = "application/json"
        json.writeValue(response.outputStream, mapOf("code" to code, "message" to message))
    }
}