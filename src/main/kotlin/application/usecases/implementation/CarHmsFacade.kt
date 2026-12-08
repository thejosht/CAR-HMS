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
import java.time.Instant
import java.util.UUID

class CarHmsFacade(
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
    private val registration = RegisterHikerHandler(hikers, identity, clock, passwords, events)
    private val profiles = UpdateHikerHandler(hikers, identity, sessions, clock, events)
    private val messages = HikeNotifications(notifications, email, events, clock)
    private val creation = CreateHikeHandler(hikes, hikers, trails, ncc, sessions, clock, events)
    private val registrations = HikeRegistrationHandler(hikes, hikers, sessions, clock, events, messages)
    private val cancellations = CancelHikeHandler(hikes, sessions, clock, events, messages)
    private val scheduled = ScheduledHikeHandler(hikes, notifications, sessions, clock, weather, events, messages)
    private val browsing = BrowseHikeHandler(hikes, hikers, sessions, clock)

    override fun registerHiker(request: RegisterHikerRequest): UUID = registration.registerHiker(request)
    override fun updateHiker(request: UpdateHikerRequest) = profiles.updateHiker(request)
    override fun changeMembershipStatus(request: ChangeMembershipStatusRequest) = profiles.changeMembershipStatus(request)
    override fun recordOrganizerCertification(request: RecordOrganizerCertificationRequest) = profiles.recordOrganizerCertification(request)
    override fun signUpForHike(request: SignUpForHikeRequest): UUID = registrations.signUpForHike(request)
    override fun cancelSignUp(request: CancelSignUpRequest) = registrations.cancelSignUp(request)
    override fun createHike(request: CreateHikeRequest): UUID = creation.createHike(request)
    override fun cancelHike(request: CancelHikeRequest) = cancellations.cancelHike(request)
    override fun closeHike(request: CloseHikeRequest) = scheduled.closeHike(request)
    override fun sendHikeReminder(request: SendHikeReminderRequest) = scheduled.sendHikeReminder(request)
    fun closeExpiredHikes(now: Instant = clock.instant()): CloseSummary = scheduled.closeExpiredHikes(now)
    fun sendRemindersForTomorrow(now: Instant = clock.instant()): ReminderSummary = scheduled.sendRemindersForTomorrow(now)
    fun finishPastHikes(now: Instant = clock.instant()): List<UUID> = scheduled.finishPastHikes(now)
    fun retryPendingNotifications(now: Instant = clock.instant()): Int = scheduled.retryPendingNotifications(now)

    override fun browseHike(request: BrowseHikeRequest): List<HikeSummary> = browsing.browseHike(request)
    fun managedHikes(): List<HikeSummary> = browsing.managedHikes()
    fun createdHike(id: UUID): HikeSummary = browsing.createdHike(id)
    fun myRegistrations(): List<RegistrationView> = browsing.myRegistrations()
    fun registration(id: UUID): RegistrationView = browsing.registration(id)
}
