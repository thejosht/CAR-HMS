package contracts

import application.dtos.queries.*
import application.services.*
import application.usecases.implementation.CarHmsFacade
import domain.hikemanagement.*
import domain.hikermanagement.*
import domain.identityandaccess.*
import domain.notifications.*
import domain.shared.*
import domain.trailinformation.*
import org.junit.jupiter.api.Assertions.*
import java.time.*
import java.util.UUID

class ContractWorld {
    val hikers = StubHikerRepository()
    val memberships = StubMembershipRepository()
    val certifications = StubCertificationRepository()
    val accounts = StubAccountRepository()
    val invitations = StubInvitationRepository()
    val hikes = StubHikeRepository()
    val signUps = StubSignUpRepository()
    val trails = StubTrailRepository()
    val notifications = StubNotificationRepository()
    val sessions = StubSessionProvider()
    val email = RecordingEmailService()
    val events = RecordingEventBus()
    val weather = StubWeatherService()
    val ncc = StubNccTrailService()
    val clock = TestClock()
    val commands = CarHmsFacade(
        HikerFacade(hikers, memberships, certifications, StubHikerFactory(), StubMembershipFactory(), StubCertificationFactory()),
        HikeFacade(hikes, signUps, StubHikeFactory(), StubSignUpFactory()),
        IdentityFacade(accounts, invitations, StubAccountFactory()),
        TrailFacade(trails), NotificationFacade(notifications, StubNotificationFactory()),
        sessions, clock, email, weather, ncc, StubPasswordHasher(), events,
    )
    val registration = linkedMapOf(
        "name" to "Alex Martin", "email" to "alex@example.com", "password" to "example-password",
        "phone" to "6135550101", "address" to "10 Main Street", "dateOfBirth" to "2000-05-10",
        "emergencyContactName" to "Amal Martin", "emergencyContactPhone" to "6135550102",
        "skillLevel" to "INTERMEDIATE", "waiverAccepted" to "false", "legalGuardianName" to "",
    )
    val profile = registration.toMutableMap()
    val certificate = linkedMapOf("certificateNumber" to "CERT01", "issuedOn" to "2026-01-01", "expiresOn" to "2026-12-31", "organizerLevel" to "DIFFICULT")
    val create = linkedMapOf(
        "organizerId" to "organizer-1", "title" to "Autumn hike", "description" to "A morning outing",
        "trailId" to "trail-1", "startsAt" to "2026-10-31T10:00", "expectedDurationMinutes" to "120",
        "registrationDeadline" to "2026-10-28T10:00", "capacity" to "12",
    )
    var browse = BrowseHikeRequest()
    var currentHike = "hike-1"
    var selectedRegistration: UUID = id("missing-registration")
    var unknownRecord = "hiker"
    var reason = "Trail closure"
    var called = false
    var returnedId: UUID? = null
    var results: List<HikeSummary> = emptyList()
    var rejection: RequestRejected? = null
    lateinit var before: Snapshot

    fun id(name: String): UUID = runCatching { UUID.fromString(name) }.getOrElse { UUID.nameUUIDFromBytes(name.toByteArray(Charsets.UTF_8)) }
    fun dateTime(text: String): LocalDateTime = if (text.length > 16 && (text.endsWith("Z") || text.drop(10).contains(Regex("[+-]\\d\\d:"))))
        OffsetDateTime.parse(text).atZoneSameInstant(clock.zone).toLocalDateTime() else LocalDateTime.parse(text)
    fun setTime(text: String) { clock.time = dateTime(text).atZone(clock.zone).toInstant() }
    fun profileFrom(values: Map<String, String>) = Profile(
        values.getValue("name"), values.getValue("email"), values.getValue("phone"), values.getValue("address"),
        LocalDate.parse(values.getValue("dateOfBirth")), values.getValue("emergencyContactName"),
        values.getValue("emergencyContactPhone"), values.getValue("skillLevel"),
    )
    fun seedHiker(name: String = "Alex", status: String = "ACTIVE"): Hiker {
        val previous = hikers.findById(id(name))
        val original = profileFrom(registration)
        val p = original.copy(name = "$name Martin", contact = original.contact.copy(email = "${name.lowercase()}@example.com"))
        val h = previous ?: Hiker(id(name), p, id("account-$name"), LiabilityWaiver(true, clock.instant()))
        hikers.save(h)
        if (memberships.all().none { it.hikerId == h.id }) memberships.save(Membership(id("membership-$name"), h.id, status, clock.instant()))
        if (accounts.all().none { it.hikerId == h.id }) accounts.save(UserAccount(h.accountId, h.id, h.profile.email, "test-hash", setOf("HIKER")))
        return h
    }
    fun hiker(name: String = "Alex") = requireNotNull(hikers.findById(id(name)))
    fun membership(name: String = "Alex") = memberships.all().single { it.hikerId == id(name) }
    fun setMembership(status: String) { seedHiker(); memberships.save(membership().copy(status = status)) }
    fun authenticate(name: String = "Alex", role: String = "HIKER") {
        val h = seedHiker(name)
        sessions.session = Session(h.accountId, h.id, role)
    }
    fun caller(description: String) {
        when (description) {
            "a visitor without a session" -> sessions.session = null
            "organizer-1" -> authenticate("organizer-1", "ORGANIZER")
            "an administrator who did not create the hike" -> authenticate("administrator", "ADMIN")
            "a hiker who is not an approved organizer", "a hiker who does not organize the hike" -> authenticate("Alex")
            "an unrelated organizer" -> authenticate("other-organizer", "ORGANIZER")
            "an organizer claiming another organizer's ID" -> authenticate("other-organizer", "ORGANIZER")
            "a user claiming an administrator's ID" -> { authenticate("Alex"); create["claimedAdministrator"] = "administrator" }
            else -> error("Unknown caller fixture: $description")
        }
    }
    fun seedTrail(name: String = "trail-1", difficulty: String = "MODERATE"): Trail = Trail(
        name, if (name == "trail-1") "Pine" else name, difficulty, "Parking lot at $name",
        true, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"),
    ).also { ncc.trails[name] = it }
    fun seedHike(alias: String = currentHike): Hike {
        currentHike = alias
        hikes.findById(id(alias))?.let { return it }
        val t = seedTrail()
        seedHiker("organizer-1")
        val details = HikeDetails(alias, "A test hike", LocalDateTime.parse("2026-10-31T10:00"), 120, LocalDateTime.parse("2026-10-28T10:00"), 3)
        return Hike(id(alias), details, t.id, t.name, t.difficulty, t.meetingPoint, id("organizer-1"), "OPEN").also(hikes::save)
    }
    fun hike() = requireNotNull(hikes.findById(id(currentHike)))
    fun setHike(status: String? = null, count: Int? = null, places: Int? = null) {
        val old = seedHike()
        hikes.save(old.copy(status = status ?: old.status, details = old.details.copy(capacity = if (count != null && places != null) count + places else old.details.capacity)))
        if (count != null) setConfirmed(count)
    }
    fun registrations(status: String? = null) = signUps.all().filter { it.hikeId == id(currentHike) && (status == null || it.status == status) }
    fun setConfirmed(count: Int) {
        val current = registrations("CONFIRMED")
        val remove = current.sortedBy { if (it.id == selectedRegistration) 1 else 0 }
            .take((current.size - count).coerceAtLeast(0)).map { it.id }.toSet()
        remove.forEach(signUps.entries::remove)
        hikes.save(hike().copy(signUpIds = hike().signUpIds.filterNot { it in remove }))
        while (registrations("CONFIRMED").size < count) {
            addSignUp("participant-${signUps.all().size}", "CONFIRMED")
        }
    }
    fun addSignUp(name: String, status: String, position: Int? = null): SignUp {
        seedHiker(name)
        val at = clock.instant().minusSeconds(3600L).plusSeconds(signUps.all().size.toLong())
        val s = SignUp(UUID.randomUUID(), id(currentHike), id(name), status, at, position)
        signUps.save(s)
        val h = hike(); hikes.save(h.copy(signUpIds = h.signUpIds + s.id))
        if (name == "Alex" || name == "Sam") selectedRegistration = s.id
        return s
    }
    fun ownRegistration(name: String = "Alex", status: String = "CONFIRMED") {
        seedHike()
        val existing = registrations().find { it.hikerId == id(name) && it.status == status }
        if (existing != null) { selectedRegistration = existing.id; return }
        val replace = if (status == "CONFIRMED") registrations("CONFIRMED").firstOrNull { it.hikerId != id("Alex") && it.hikerId != id("Sam") } else null
        if (replace != null) { signUps.save(replace.copy(hikerId = seedHiker(name).id)); selectedRegistration = replace.id }
        else selectedRegistration = addSignUp(name, status, if (status == "WAITLISTED") waiting().size + 1 else null).id
    }
    fun waiting() = registrations("WAITLISTED").sortedBy { it.waitlistPosition }
    fun setWaiting(names: List<String>) {
        val removed = registrations("WAITLISTED").map { it.id }.toSet()
        signUps.entries.entries.removeIf { it.value.hikeId == id(currentHike) && it.value.status == "WAITLISTED" }
        hikes.save(hike().copy(signUpIds = hike().signUpIds.filterNot { it in removed }))
        names.forEachIndexed { i, n -> addSignUp(n, "WAITLISTED", i + 1) }
        registrations().find { it.hikerId == id("Alex") }?.let { selectedRegistration = it.id }
    }
    fun submitProfile(email: String = "new-alex@example.com") {
        profile.putAll(registration); profile["name"] = "Alex Updated"; profile["email"] = email; profile["phone"] = "6135550199"
    }
    fun registrationRequest(code: String) = RegisterHikerRequest(
        code, registration.getValue("name"), registration.getValue("email"), registration.getValue("password"),
        registration.getValue("phone"), registration.getValue("address"), LocalDate.parse(registration.getValue("dateOfBirth")),
        registration.getValue("emergencyContactName"), registration.getValue("emergencyContactPhone"), registration.getValue("skillLevel"),
        registration.getValue("waiverAccepted").toBoolean(), registration["legalGuardianName"]?.ifBlank { null },
    )
    fun updateRequest(target: UUID) = UpdateHikerRequest(target, profile.getValue("name"), profile.getValue("email"), profile.getValue("phone"), profile.getValue("address"), LocalDate.parse(profile.getValue("dateOfBirth")), profile.getValue("emergencyContactName"), profile.getValue("emergencyContactPhone"), profile.getValue("skillLevel"))
    fun certificationRequest(target: UUID) = RecordOrganizerCertificationRequest(sessions.session?.userId ?: id("anonymous"), target, certificate.getValue("certificateNumber"), LocalDate.parse(certificate.getValue("issuedOn")), LocalDate.parse(certificate.getValue("expiresOn")), certificate.getValue("organizerLevel"))
    fun createRequest() = CreateHikeRequest(id(create.getValue("organizerId")), create.getValue("title"), create.getValue("description"), create.getValue("trailId"), dateTime(create.getValue("startsAt")), create.getValue("expectedDurationMinutes").toInt(), dateTime(create.getValue("registrationDeadline")), create.getValue("capacity").toInt())
    fun invoke(action: () -> Any?) {
        before = snapshot(); called = true; rejection = null
        try {
            when (val result = action()) {
                is UUID -> returnedId = result
                is List<*> -> { @Suppress("UNCHECKED_CAST") results = result as List<HikeSummary> }
            }
        } catch (e: RequestRejected) { rejection = e }
    }
    fun successful() { assertNull(rejection, "The request should succeed") }
    fun refused(expectedReason: String? = null) {
        assertNotNull(rejection, "The request should be refused")
        if (expectedReason != null) assertEquals(expectedReason, rejection!!.reason)
    }
    fun newHiker() = hikers.all().single { h -> before.hikers.none { it.id == h.id } }
    fun newRegistration() = signUps.all().single { s -> before.signUps.none { it.id == s.id } }
    fun registrationFor(name: String) = registrations().filter { it.hikerId == id(name) }.maxBy { it.registeredAt }
    fun assertCounts(confirmed: Int, places: Int) {
        assertEquals(confirmed, registrations("CONFIRMED").size)
        assertEquals(places, hike().details.capacity - registrations("CONFIRMED").size)
    }
    fun assertWaiting(names: List<String>) { assertEquals(names.map(::id), waiting().map { it.hikerId }) }
    fun assertUnchanged() { assertEquals(before, snapshot()) }
    fun assertHikersUnchanged() {
        val now = snapshot()
        assertEquals(before.hikers, now.hikers); assertEquals(before.memberships, now.memberships)
        assertEquals(before.certifications, now.certifications); assertEquals(before.accounts, now.accounts)
    }
    fun assertHikesUnchanged() {
        assertEquals(before.hikes, hikes.all()); assertEquals(before.signUps, signUps.all())
    }
    fun assertNoEmails(type: String? = null) { assertTrue(email.sent.none { type == null || it.type == type }) }
    fun assertEmail(name: String, type: String, content: String? = null) {
        val sent = email.sent.filter { it.recipientId == id(name) && it.type == type }
        assertEquals(1, sent.size)
        if (content != null) assertTrue(sent.single().body.contains(content))
    }
    fun reminders() = email.sent.filter { it.type == "HIKE_REMINDER" }
    fun assertReminderRecipients() {
        val expected = before.signUps.filter { it.hikeId == id(currentHike) && it.status == "CONFIRMED" }.map { it.hikerId }.sortedBy { it.toString() }
        assertEquals(expected, reminders().map { it.recipientId }.sortedBy { it.toString() })
    }
    fun snapshot() = Snapshot(hikers.all(), memberships.all(), certifications.all(), accounts.all(), invitations.all(), hikes.all(), signUps.all(), trails.all(), notifications.all(), email.sent.toList(), events.published.toList())
}

data class Snapshot(
    val hikers: List<Hiker>, val memberships: List<Membership>, val certifications: List<Certification>,
    val accounts: List<UserAccount>, val invitations: List<InvitationCode>, val hikes: List<Hike>,
    val signUps: List<SignUp>, val trails: List<Trail>, val notifications: List<Notification>,
    val emails: List<Notification>, val events: List<DomainEvent>,
)
