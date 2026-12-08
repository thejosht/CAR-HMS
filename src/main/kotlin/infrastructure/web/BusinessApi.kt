package infrastructure.web

import application.dtos.queries.*
import application.services.Session
import application.services.SessionProvider
import application.usecases.GenerateTrailUsageReport
import application.usecases.implementation.CarHmsFacade
import application.usecases.implementation.HikerQueries
import application.usecases.implementation.TrailCatalog
import domain.shared.RejectionKind
import domain.shared.RequestRejected
import infrastructure.persistence.CommandTransactions
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

data class ProfileInput(
    val name: String, val email: String, val phone: String, val address: String,
    val dateOfBirth: LocalDate, val emergencyContactName: String, val emergencyContactPhone: String,
    val skillLevel: String,
)
data class MembershipInput(val membershipStatus: String)
data class CertificationInput(val certificateNumber: String, val issuedOn: LocalDate, val expiresOn: LocalDate, val organizerLevel: String)
data class CreateHikeInput(
    val title: String, val description: String, val trailId: String, val startsAt: LocalDateTime,
    val expectedDurationMinutes: Int, val registrationDeadline: LocalDateTime, val capacity: Int,
)
data class CancelHikeInput(val reason: String)

@RestController
@RequestMapping("/api")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled"], havingValue = "true")
class HikerController(
    private val commands: CarHmsFacade,
    private val profiles: HikerQueries,
    private val sessions: SessionProvider,
    private val transactions: CommandTransactions,
) {
    @PostMapping("/hikers")
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@RequestBody input: RegisterHikerRequest) = transactions.write {
        mapOf("hikerId" to commands.registerHiker(input))
    }

    @GetMapping("/me/profile")
    fun profile() = transactions.read { profiles.myProfile() }

    @PutMapping("/me/profile")
    fun updateProfile(@RequestBody input: ProfileInput) = transactions.write {
        commands.updateHiker(UpdateHikerRequest(
            sessions.hikerId(), input.name, input.email, input.phone, input.address, input.dateOfBirth,
            input.emergencyContactName, input.emergencyContactPhone, input.skillLevel,
        ))
        profiles.myProfile()
    }

    @GetMapping("/admin/hikers")
    fun adminHikers() = transactions.read { profiles.adminHikers() }

    @PutMapping("/admin/hikers/{hikerId}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun membership(@PathVariable hikerId: UUID, @RequestBody input: MembershipInput) = transactions.write {
        commands.changeMembershipStatus(ChangeMembershipStatusRequest(sessions.signedIn().userId, hikerId, input.membershipStatus))
    }

    @PostMapping("/admin/hikers/{hikerId}/certifications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun certification(@PathVariable hikerId: UUID, @RequestBody input: CertificationInput) = transactions.write {
        commands.recordOrganizerCertification(RecordOrganizerCertificationRequest(
            sessions.signedIn().userId, hikerId, input.certificateNumber, input.issuedOn, input.expiresOn, input.organizerLevel,
        ))
    }
}

@RestController
@RequestMapping("/api")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled"], havingValue = "true")
class HikeController(
    private val commands: CarHmsFacade,
    private val sessions: SessionProvider,
    private val transactions: CommandTransactions,
) {
    @GetMapping("/hikes")
    fun browse(
        @RequestParam(required = false) trailName: String?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) date: LocalDate?,
        @RequestParam(required = false) difficulty: String?,
        @RequestParam(defaultValue = "false") includeFull: Boolean,
    ) = transactions.read {
        commands.browseHike(BrowseHikeRequest(trailName, date, difficulty, sessions.current()?.hikerId, includeFull))
    }

    @GetMapping("/hikes/manage")
    fun manage() = transactions.read { commands.managedHikes() }

    @PostMapping("/hikes")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@RequestBody input: CreateHikeInput) = transactions.write {
        val id = commands.createHike(CreateHikeRequest(
            sessions.hikerId(), input.title, input.description, input.trailId, input.startsAt,
            input.expectedDurationMinutes, input.registrationDeadline, input.capacity,
        ))
        commands.createdHike(id)
    }

    @PostMapping("/hikes/{hikeId}/registrations")
    @ResponseStatus(HttpStatus.CREATED)
    fun signUp(@PathVariable hikeId: UUID) = transactions.write {
        commands.registration(commands.signUpForHike(SignUpForHikeRequest(sessions.hikerId(), hikeId)))
    }

    @GetMapping("/me/registrations")
    fun registrations() = transactions.read { commands.myRegistrations() }

    @PostMapping("/registrations/{registrationId}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancelRegistration(@PathVariable registrationId: UUID) = transactions.write {
        commands.cancelSignUp(CancelSignUpRequest(sessions.hikerId(), registrationId))
    }

    @PostMapping("/hikes/{hikeId}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancel(@PathVariable hikeId: UUID, @RequestBody input: CancelHikeInput) = transactions.write {
        commands.cancelHike(CancelHikeRequest(sessions.signedIn().userId, hikeId, input.reason))
    }
}

@RestController
@RequestMapping("/api")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled"], havingValue = "true")
class TrailController(
    private val catalog: TrailCatalog,
    private val reports: GenerateTrailUsageReport,
    private val transactions: CommandTransactions,
) {
    @GetMapping("/trails")
    fun trails(@RequestParam(required = false) name: String?) = transactions.read { catalog.list(name) }

    @PostMapping("/admin/reports/trail-usage")
    @ResponseStatus(HttpStatus.CREATED)
    fun report(@RequestBody input: TrailUsageRequest) = transactions.write {
        reports.generateTrailUsageReport(input)
    }
}

private fun SessionProvider.signedIn(): Session =
    current() ?: throw RequestRejected("authentication is required", RejectionKind.UNAUTHENTICATED)

private fun SessionProvider.hikerId(): UUID =
    signedIn().let { session ->
        session.hikerId?.takeIf { session.role in setOf("HIKER", "ORGANIZER") }
            ?: throw RequestRejected("a hiker account is required", RejectionKind.FORBIDDEN)
    }
