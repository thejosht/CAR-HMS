package application.usecases.implementation

import application.dtos.queries.*
import application.services.*
import application.usecases.*
import domain.hikemanagement.HikeFacade
import domain.hikermanagement.HikerFacade
import domain.identityandaccess.IdentityFacade
import domain.notifications.NotificationFacade
import domain.shared.DomainEventBus
import domain.trailinformation.TrailFacade
import java.time.Clock
import java.util.UUID

class CarHmsCommands(
    private val hikers: HikerFacade,
    private val hikes: HikeFacade,
    private val identity: IdentityFacade,
    private val trails: TrailFacade,
    private val notifications: NotificationFacade,
    private val sessions: SessionProvider,
    private val clock: Clock,
    private val email: EmailService,
    private val weather: WeatherService,
    private val ncc: NccTrailService,
    private val passwords: PasswordHasher,
    private val events: DomainEventBus,
) : RegisterHiker, UpdateHiker, SignUpForHike, CancelSignUp, CreateHike,
    CancelHike, CloseHike, SendHikeReminder, BrowseHike {
    override fun registerHiker(request: RegisterHikerRequest): UUID = TODO("registerHiker")
    override fun updateHiker(request: UpdateHikerRequest): Unit = TODO("updateHiker")
    override fun changeMembershipStatus(request: ChangeMembershipStatusRequest): Unit = TODO("changeMembershipStatus")
    override fun recordOrganizerCertification(request: RecordOrganizerCertificationRequest): Unit = TODO("recordOrganizerCertification")
    override fun signUpForHike(request: SignUpForHikeRequest): UUID = TODO("signUpForHike")
    override fun cancelSignUp(request: CancelSignUpRequest): Unit = TODO("cancelSignUp")
    override fun createHike(request: CreateHikeRequest): UUID = TODO("createHike")
    override fun cancelHike(request: CancelHikeRequest): Unit = TODO("cancelHike")
    override fun closeHike(request: CloseHikeRequest): Unit = TODO("closeHike")
    override fun sendHikeReminder(request: SendHikeReminderRequest): Unit = TODO("sendHikeReminder")
    override fun browseHike(request: BrowseHikeRequest): List<HikeSummary> = TODO("browseHike")
}
