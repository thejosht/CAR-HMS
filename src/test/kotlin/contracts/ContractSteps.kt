package contracts

import application.dtos.queries.*
import application.services.Session
import domain.hikemanagement.*
import domain.hikermanagement.*
import domain.identityandaccess.*
import domain.shared.RequestRejected
import io.cucumber.java.After
import io.cucumber.java.Scenario
import io.cucumber.datatable.DataTable
import io.cucumber.java.en.Given
import io.cucumber.java.en.When
import io.cucumber.java.en.Then
import org.junit.jupiter.api.Assertions.*
import java.time.*

class ContractSteps {
    private val w = ContractWorld()

    @After("@createHike or @signUpForHike or @cancelSignUp or @cancelHike or @browseHike or @closeHike or @sendHikeReminder")
    fun checkHikeChangesAndEvents(scenario: Scenario) {
        if (scenario.isFailed || !w.called) return
        if (w.rejection != null) {
            w.assertUnchanged()
            return
        }
        val after = w.snapshot()
        val expected = mutableSetOf<Pair<String, java.util.UUID>>()
        for (hike in after.hikes) {
            val old = w.before.hikes.find { it.id == hike.id }
            if (old == null) expected.add("HikeCreated" to hike.id)
            else if (old.status != hike.status) expected.add(when (hike.status) {
                "FULL" -> "HikeFull"
                "OPEN" -> "HikeReopened"
                "CANCELLED" -> "HikeCancelled"
                "CLOSED" -> "HikeClosed"
                else -> error("Unexpected status change: ${hike.status}")
            } to hike.id)
            else if (old.signUpIds != hike.signUpIds) expected.add("HikeRegistrationAdded" to hike.id)
            val registrations = after.signUps.filter { it.hikeId == hike.id }
            assertEquals(registrations.map { it.id }.toSet(), hike.signUpIds.toSet())
            assertEquals(hike.signUpIds.size, hike.signUpIds.toSet().size)
            assertTrue(registrations.count { it.status == "CONFIRMED" } <= hike.details.capacity)
            val waiting = registrations.filter { it.status == "WAITLISTED" }.sortedBy { it.waitlistPosition }
            assertEquals((1..waiting.size).toList(), waiting.map { it.waitlistPosition })
        }
        for (registration in after.signUps) {
            val old = w.before.signUps.find { it.id == registration.id }
            if (old == null) expected.add("SignUpCreated" to registration.id)
            else {
                assertEquals(old.registeredAt, registration.registeredAt)
                if (old.status != registration.status) expected.add(when (registration.status) {
                    "CANCELLED" -> "SignUpCancelled"
                    "CONFIRMED" -> "SignUpPromotedFromWaitlist"
                    else -> error("Unexpected registration change: ${registration.status}")
                } to registration.id)
                else if (old.waitlistPosition != registration.waitlistPosition) expected.add("WaitlistPositionChanged" to registration.id)
            }
        }
        val newNotifications = after.notifications.filter { n -> w.before.notifications.none { it.id == n.id } }
        newNotifications.forEach { notification ->
            val sent = notification.status == "SENT"
            expected.add((if (sent) "NotificationSent" else "NotificationQueued") to notification.id)
            assertEquals(if (sent) w.clock.instant() else null, notification.sentAt)
            assertEquals(w.clock.instant(), notification.createdAt)
        }
        assertEquals(newNotifications.filter { it.status == "SENT" }.map { it.id }.toSet(), w.email.sent.map { it.id }.toSet())
        assertEquals(expected, w.events.published.map { it.name to it.aggregateId }.toSet())
        assertEquals(expected.size, w.events.published.size)
        assertTrue(w.events.published.all { it.at == w.clock.instant() })
        if ("@browseHike" in scenario.sourceTagNames) w.assertUnchanged()
    }

    @When("the closure task runs twice")
    fun closeTwice() {
        w.invoke { repeat(2) { w.commands.closeHike(CloseHikeRequest(w.id(w.currentHike))) } }
    }

    @Then("the closure is recorded once")
    fun closureRecordedOnce() {
        w.successful()
        assertEquals(1, w.hike().history.count { it.status == "CLOSED" })
        assertEquals(1, w.events.published.count { it.name == "HikeClosed" })
    }

    @When("the reminder task runs twice")
    fun remindTwice() {
        w.invoke { repeat(2) { w.commands.sendHikeReminder(SendHikeReminderRequest(w.id(w.currentHike))) } }
    }

    @Given("the weather service throws an unavailable error")
    fun weatherServiceThrows() { w.weather.available = false }

    @Given("the system clock uses UTC")
    fun systemClockUsesUtc() { w.clock.localZone = ZoneId.of("UTC") }

    @Then("one reminder per confirmed participant is pending")
    fun remindersArePending() {
        w.successful()
        val pending = w.notifications.all().filter { it.type == "HIKE_REMINDER" }
        assertEquals(w.registrations("CONFIRMED").map { it.hikerId }.toSet(), pending.map { it.recipientId }.toSet())
        assertEquals(w.registrations("CONFIRMED").size, pending.size)
        assertTrue(pending.all { it.status == "PENDING" && it.sentAt == null })
        assertTrue(w.email.sent.isEmpty())
    }

    @Given("trail {string} opens on {string} and closes on {string}")
    fun setTrailOpeningDates(id: String, from: String, to: String) {
        val trail = w.ncc.trails.getValue(id)
        w.ncc.trails[id] = trail.copy(opensOn = LocalDate.parse(from), closesOn = LocalDate.parse(to))
    }

    @Given("the returned trail has a different ID from the requested trail")
    fun trailResponseHasTheWrongId() {
        w.ncc.trails["trail-1"] = w.ncc.trails.getValue("trail-1").copy(id = "another-trail")
    }

    @Given("all waiting registrations have the same registration time")
    fun waitingRegistrationsHaveTheSameTime() {
        val at = w.waiting().first().registeredAt
        w.waiting().forEach { w.signUps.save(it.copy(registeredAt = at)) }
    }

    @Given("the email service is unavailable")
    fun emailServiceIsUnavailable() { w.email.available = false }

    @Then("Alex's confirmation email is pending")
    fun confirmationIsPending() {
        val pending = w.notifications.all().single { it.recipientId == w.id("Alex") }
        assertEquals("SIGNUP_CONFIRMATION", pending.type)
        assertEquals("PENDING", pending.status)
        assertNull(pending.sentAt)
        assertTrue(w.email.sent.isEmpty())
    }

    @Given("one previous registration for this hike is already cancelled")
    fun addPreviouslyCancelledRegistration() { w.addSignUp("former-participant", "CANCELLED") }

    @Then("the previously cancelled registration is unchanged and receives no email")
    fun previousCancellationIsPreserved() {
        val old = w.before.signUps.single { it.hikerId == w.id("former-participant") }
        assertEquals(old, w.signUps.findById(old.id))
        assertTrue(w.email.sent.none { it.recipientId == old.hikerId })
    }

    @After("@registerHiker or @updateHiker or @changeMembershipStatus or @recordOrganizerCertification")
    fun checkHikerChangesAndEvents(scenario: Scenario) {
        if (scenario.isFailed || !w.called) return
        if (w.rejection != null) {
            w.assertUnchanged()
            return
        }

        val expected = mutableSetOf<Pair<String, java.util.UUID>>()
        val after = w.snapshot()
        if ("@registerHiker" in scenario.sourceTagNames) {
            val hiker = w.newHiker()
            val account = after.accounts.single { it.hikerId == hiker.id }
            val membership = after.memberships.single { it.hikerId == hiker.id }
            val invitation = after.invitations.single { it.usedBy == account.id }
            assertEquals(hiker.accountId, account.id)
            assertNotEquals(w.registration.getValue("password"), account.passwordHash)
            assertTrue(account.passwordHash.isNotBlank())
            expected.add("HikerRegistered" to hiker.id)
            expected.add("MembershipActivated" to membership.id)
            expected.add("UserAccountCreated" to account.id)
            expected.add("InvitationCodeUsed" to invitation.id)
        }
        if ("@updateHiker" in scenario.sourceTagNames) {
            after.hikers.filter { h -> w.before.hikers.single { it.id == h.id } != h }
                .forEach { expected.add("HikerUpdated" to it.id) }
            after.accounts.filter { a -> w.before.accounts.single { it.id == a.id }.email != a.email }
                .forEach { expected.add("UserAccountEmailChanged" to it.id) }
        }
        if ("@changeMembershipStatus" in scenario.sourceTagNames) {
            after.memberships.filter { m -> w.before.memberships.single { it.id == m.id }.status != m.status }
                .forEach { expected.add("MembershipStatusChanged" to it.id) }
        }
        if ("@recordOrganizerCertification" in scenario.sourceTagNames) {
            after.certifications.filter { c -> w.before.certifications.none { it.id == c.id } }
                .forEach { expected.add("CertificationRecorded" to it.id) }
            after.accounts.filter { a -> "ORGANIZER" !in w.before.accounts.single { it.id == a.id }.roles && "ORGANIZER" in a.roles }
                .forEach { expected.add("OrganizerApproved" to it.id) }
        }
        val published = w.events.published
        assertEquals(expected, published.map { it.name to it.aggregateId }.toSet())
        assertEquals(expected.size, published.size, "A state change must not publish duplicate events")
        assertTrue(published.all { it.at == w.clock.instant() })
        assertTrue(published.none { it.details.values.contains(w.registration.getValue("password")) })
    }

    @Given("Alex submits the currently stored personal details")
    fun alexSubmitsTheStoredProfile() {
        val p = w.hiker().profile
        w.profile.putAll(mapOf(
            "name" to p.name, "email" to p.email, "phone" to p.phone, "address" to p.address,
            "dateOfBirth" to p.dateOfBirth.toString(), "emergencyContactName" to p.emergencyContactName,
            "emergencyContactPhone" to p.emergencyContactPhone, "skillLevel" to p.skillLevel,
        ))
    }

    @Then("Alex's account email matches the submitted profile email")
    fun alexAccountEmailMatchesTheProfile() {
        assertEquals(w.profile.getValue("email"), w.accounts.findById(w.hiker().accountId)!!.email)
    }

    @Then("no domain event is published")
    fun noDomainEventIsPublished() {
        assertTrue(w.events.published.isEmpty())
    }

    @When("changeMembershipStatus is called for Alex using another administrator's ID")
    fun membershipChangeUsesAnotherAdministratorId() {
        w.invoke { w.commands.changeMembershipStatus(ChangeMembershipStatusRequest(w.id("another-administrator"), w.id("Alex"), "SUSPENDED")) }
    }

    @When("recordOrganizerCertification is called for Alex using another administrator's ID")
    fun certificationUsesAnotherAdministratorId() {
        w.invoke { w.commands.recordOrganizerCertification(w.certificationRequest(w.id("Alex")).copy(administratorId = w.id("another-administrator"))) }
    }

    @Then("the request is refused because the administrator ID does not match the authenticated caller")
    fun administratorIdentityMustMatchTheSession() {
        w.refused("the administrator ID does not match the authenticated caller")
    }

    @Given("hike {string} starts at {string}")
    fun hikeStartsAt(p0: String, p1: String) {
        w.seedHike(p0); val h = w.hike(); w.hikes.save(h.copy(details = h.details.copy(startsAt = w.dateTime(p1))))
    }

    @Given("the current Ottawa time is {string}")
    fun theCurrentOttawaTimeIs(p0: String) {
        w.setTime(p0)
    }

    @Given("{string} organizes hike {string}")
    fun organizesHike(p0: String, p1: String) {
        w.seedHike(p1); w.seedHiker(p0); w.hikes.save(w.hike().copy(organizerId = w.id(p0)))
    }

    @Given("the hike has confirmed and waitlisted registrations")
    fun theHikeHasConfirmedAndWaitlistedRegistrations() {
        w.setConfirmed(3); w.setWaiting(listOf("Sam", "Taylor"))
    }

    @Given("a cancel request identifies hike {string} with reason {string}")
    fun aCancelRequestIdentifiesHikeWithReason(p0: String, p1: String) {
        w.currentHike = p0; w.reason = p1
    }

    @Given("the authenticated caller is {string}")
    fun theAuthenticatedCallerIs(p0: String) {
        w.caller(p0)
    }

    @Given("the hike status is {string}")
    fun theHikeStatusIs(p0: String) {
        w.setHike(status = p0)
    }

    @When("cancelHike is called with the request and the authenticated caller identity")
    fun cancelhikeIsCalledWithTheRequestAndTheAuthenticatedCallerIdentity() {
        w.invoke { w.commands.cancelHike(CancelHikeRequest(if (w.create.containsKey("claimedAdministrator")) w.id("administrator") else w.sessions.session?.userId ?: w.id("anonymous"), w.id(w.currentHike), w.reason)) }
    }

    @Then("the hike status becomes {string}")
    fun theHikeStatusBecomes(p0: String) {
        w.successful(); assertEquals(p0, w.hike().status)
    }

    @Then("every confirmed and waitlisted registration becomes {string}")
    fun everyConfirmedAndWaitlistedRegistrationBecomes(p0: String) {
        val ids = w.before.signUps.filter { it.hikeId == w.id(w.currentHike) && it.status in setOf("CONFIRMED", "WAITLISTED") }.map { it.id }; assertTrue(ids.isNotEmpty()); ids.forEach { assertEquals(p0, w.signUps.findById(it)!!.status) }
    }

    @Then("those hikers receive a cancellation email containing {string}")
    fun thoseHikersReceiveACancellationEmailContaining(p0: String) {
        w.before.signUps.filter { it.hikeId == w.id(w.currentHike) && it.status in setOf("CONFIRMED", "WAITLISTED") }.forEach { s -> val email = w.email.sent.single { it.recipientId == s.hikerId && it.type == "CANCELLATION" }; assertTrue(email.body.contains(p0)) }
    }

    @Then("the caller is recorded as responsible for cancelling the hike")
    fun theCallerIsRecordedAsResponsibleForCancellingTheHike() {
        val change = w.hike().history.last(); assertEquals("CANCELLED", change.status); assertEquals(w.sessions.session!!.userId, change.sourceId); assertEquals(w.sessions.session!!.role, change.sourceType)
    }

    @Then("no waiting-list promotion occurs")
    fun noWaitingListPromotionOccurs() {
        val waitingIds = w.before.signUps.filter { it.status == "WAITLISTED" }.map { it.id }; assertTrue(waitingIds.none { w.signUps.findById(it)?.status == "CONFIRMED" }); w.assertNoEmails("PROMOTION")
    }

    @Then("new registrations are refused")
    fun newRegistrationsAreRefused() {
        val previous = w.sessions.session; w.authenticate(); assertThrows(RequestRejected::class.java) { w.commands.signUpForHike(SignUpForHikeRequest(w.id("Alex"), w.id(w.currentHike))) }; w.sessions.session = previous
    }

    @Given("the caller is {string}")
    fun theCallerIs(p0: String) {
        w.caller(p0)
    }

    @When("cancelHike is called with the request")
    fun cancelhikeIsCalledWithTheRequest() {
        w.invoke { w.commands.cancelHike(CancelHikeRequest(if (w.create.containsKey("claimedAdministrator")) w.id("administrator") else w.sessions.session?.userId ?: w.id("anonymous"), w.id(w.currentHike), w.reason)) }
    }

    @Then("the request is refused")
    fun theRequestIsRefused() {
        w.refused()
    }

    @Then("the hike, registrations and lifecycle history are unchanged")
    fun theHikeRegistrationsAndLifecycleHistoryAreUnchanged() {
        w.assertHikesUnchanged()
    }

    @Then("no cancellation email is sent")
    fun noCancellationEmailIsSent() {
        w.assertNoEmails("CANCELLATION")
    }

    @Given("{string} is authenticated")
    fun isAuthenticated(p0: String) {
        w.authenticate(p0, "ORGANIZER")
    }

    @Then("the hike and registrations are unchanged")
    fun theHikeAndRegistrationsAreUnchanged() {
        w.assertHikesUnchanged()
    }

    @Given("{string}")
    fun cancellationCondition(p0: String) {
        when (p0) {
            "the reason is blank" -> w.reason = ""
            "the hike does not exist" -> w.currentHike = "missing-hike"
            "the hike is already CANCELLED" -> w.setHike(status = "CANCELLED")
            "the hike is already FINISHED" -> w.setHike(status = "FINISHED")
            else -> error("Unknown cancellation condition: $p0")
        }
    }

    @Then("the request is refused without changing stored data or sending email")
    fun theRequestIsRefusedWithoutChangingStoredDataOrSendingEmail() {
        w.refused(); w.assertNoEmails(); w.assertHikesUnchanged()
    }

    @Given("hiker Alex exists with membership status {string}")
    fun hikerAlexExistsWithMembershipStatus(p0: String) {
        w.seedHiker(status = p0)
    }

    @Given("Alex has a stored personal profile and emergency contact")
    fun alexHasAStoredPersonalProfileAndEmergencyContact() {
        assertNotNull(w.hiker().profile.emergencyContactName); w.profile.putAll(w.registration)
    }

    @Given("Alex is authenticated")
    fun alexIsAuthenticated() {
        w.authenticate()
    }

    @Given("Alex submits valid personal details with an unused email address")
    fun alexSubmitsValidPersonalDetailsWithAnUnusedEmailAddress() {
        w.submitProfile()
    }

    @When("updateHiker is called for Alex")
    fun updatehikerIsCalledForAlex() {
        w.invoke { w.commands.updateHiker(w.updateRequest(w.id("Alex"))) }
    }

    @Then("Alex's profile matches the submitted details")
    fun alexSProfileMatchesTheSubmittedDetails() {
        w.successful(); assertEquals(w.profileFrom(w.profile), w.hiker().profile)
    }

    @Then("Alex's membership status and organizer certification are unchanged")
    fun alexSMembershipStatusAndOrganizerCertificationAreUnchanged() {
        assertEquals(w.before.memberships, w.memberships.all()); assertEquals(w.before.certifications, w.certifications.all())
    }

    @Given("hiker Sam exists")
    fun hikerSamExists() {
        w.seedHiker("Sam")
    }

    @When("updateHiker is called by Alex for Sam")
    fun updatehikerIsCalledByAlexForSam() {
        w.invoke { w.commands.updateHiker(w.updateRequest(w.id("Sam"))) }
    }

    @Then("the request is refused because the profile belongs to another hiker")
    fun theRequestIsRefusedBecauseTheProfileBelongsToAnotherHiker() {
        w.refused("the profile belongs to another hiker")
    }

    @Then("no hiker data is changed")
    fun noHikerDataIsChanged() {
        w.assertHikersUnchanged()
    }

    @Given("there is no authenticated session")
    fun thereIsNoAuthenticatedSession() {
        w.sessions.session = null
    }

    @Then("the request is refused because authentication is required")
    fun theRequestIsRefusedBecauseAuthenticationIsRequired() {
        w.refused("authentication is required")
    }

    @Given("hiker Sam uses {string}")
    fun hikerSamUses(p0: String) {
        val h = w.seedHiker("Sam"); w.hikers.save(h.copy(profile = h.profile.copy(contact = h.profile.contact.copy(email = p0))))
    }

    @Given("Alex submits {string} as the new email address")
    fun alexSubmitsAsTheNewEmailAddress(p0: String) {
        w.submitProfile(p0)
    }

    @Then("the request is refused because the email address is already in use")
    fun theRequestIsRefusedBecauseTheEmailAddressIsAlreadyInUse() {
        w.refused("the email address is already in use")
    }

    @Then("Alex's previous profile is unchanged")
    fun alexSPreviousProfileIsUnchanged() {
        assertEquals(w.before.hikers.single { it.id == w.id("Alex") }, w.hiker())
    }

    @Given("Alex submits valid personal details with Alex's current email address")
    fun alexSubmitsValidPersonalDetailsWithAlexSCurrentEmailAddress() {
        w.submitProfile(w.hiker().profile.email)
    }

    @Given("today is {string}")
    fun todayIs(p0: String) {
        w.clock.time = LocalDate.parse(p0).atStartOfDay(w.clock.zone).toInstant()
    }

    @Given("Alex submits otherwise valid personal details")
    fun alexSubmitsOtherwiseValidPersonalDetails() {
        w.submitProfile()
    }

    @Given("the profile field {string} is {string}")
    fun theProfileFieldIs(p0: String, p1: String) {
        w.profile[p0] = p1
    }

    @Then("the request is refused because the personal details are invalid")
    fun theRequestIsRefusedBecauseThePersonalDetailsAreInvalid() {
        w.refused("the personal details are invalid")
    }

    @Given("the caller is authenticated")
    fun theCallerIsAuthenticated() {
        w.authenticate()
    }

    @Given("the requested hiker ID does not exist")
    fun theRequestedHikerIdDoesNotExist() {
        w.unknownRecord = "hiker"
    }

    @When("updateHiker is called for that ID")
    fun updatehikerIsCalledForThatId() {
        w.invoke { w.commands.updateHiker(w.updateRequest(w.id("missing-hiker"))) }
    }

    @Then("the request is refused because the hiker does not exist")
    fun theRequestIsRefusedBecauseTheHikerDoesNotExist() {
        w.refused("the hiker does not exist")
    }

    @Given("hike {string} has registration deadline {string}")
    fun hikeHasRegistrationDeadline(p0: String, p1: String) {
        w.seedHike(p0); val h = w.hike(); w.hikes.save(h.copy(details = h.details.copy(registrationDeadline = w.dateTime(p1)))); w.setConfirmed(2); w.setWaiting(listOf("Sam"))
    }

    @Given("the request identifies hike {string}")
    fun theRequestIdentifiesHike(p0: String) {
        w.currentHike = p0
    }

    @Given("the caller is the authorized scheduled system task")
    fun theCallerIsTheAuthorizedScheduledSystemTask() {
        w.sessions.session = Session(w.id("scheduled-task"), null, "SYSTEM_TASK")
    }

    @When("closeHike is called with the request")
    fun closehikeIsCalledWithTheRequest() {
        w.invoke { w.commands.closeHike(CloseHikeRequest(w.id(w.currentHike))) }
    }

    @Then("both new registrations and registration cancellations are refused")
    fun bothNewRegistrationsAndRegistrationCancellationsAreRefused() {
        val previous = w.sessions.session; val s = w.registrations("CONFIRMED").first()
        w.sessions.session = Session(w.id("account-participant"), s.hikerId, "HIKER")
        assertThrows(RequestRejected::class.java) { w.commands.signUpForHike(SignUpForHikeRequest(s.hikerId, s.hikeId)) }
        assertThrows(RequestRejected::class.java) { w.commands.cancelSignUp(CancelSignUpRequest(s.hikerId, s.id)) }
        w.sessions.session = previous
    }

    @Then("existing registrations and waiting-list order are retained")
    fun existingRegistrationsAndWaitingListOrderAreRetained() {
        assertEquals(w.before.signUps, w.signUps.all())
    }

    @Then("the lifecycle change records the system task as its source")
    fun theLifecycleChangeRecordsTheSystemTaskAsItsSource() {
        val change = w.hike().history.last(); assertEquals("SYSTEM_TASK", change.sourceType); assertEquals(w.id("scheduled-task"), change.sourceId)
    }

    @Then("the request is refused and the hike remains {string}")
    fun theRequestIsRefusedAndTheHikeRemains(p0: String) {
        w.refused(); assertEquals(p0, w.hike().status)
    }

    @Then("no closing lifecycle record is added")
    fun noClosingLifecycleRecordIsAdded() {
        assertEquals(w.before.hikes, w.hikes.all()); assertEquals(w.before.events, w.events.published)
    }

    @Then("no duplicate lifecycle record is added")
    fun noDuplicateLifecycleRecordIsAdded() {
        assertEquals(w.before.hikes, w.hikes.all()); assertEquals(w.before.events, w.events.published)
    }

    @Given("the caller is not the authorized scheduled system task")
    fun theCallerIsNotTheAuthorizedScheduledSystemTask() {
        w.authenticate()
    }

    @Then("the request is refused without changing the hike")
    fun theRequestIsRefusedWithoutChangingTheHike() {
        w.refused(); w.assertHikesUnchanged()
    }

    @Given("the requested hike does not exist")
    fun theRequestedHikeDoesNotExist() {
        w.currentHike = "missing-hike"
    }

    @Then("the request is refused without creating or changing any hike")
    fun theRequestIsRefusedWithoutCreatingOrChangingAnyHike() {
        w.refused(); w.assertHikesUnchanged()
    }

    @Given("hiker Alex exists with a stored profile")
    fun hikerAlexExistsWithAStoredProfile() {
        w.seedHiker()
    }

    @Given("the caller is an authenticated administrator")
    fun theCallerIsAnAuthenticatedAdministrator() {
        w.authenticate("administrator", "ADMIN")
    }

    @Given("Alex's membership status is {string}")
    fun alexSMembershipStatusIs(p0: String) {
        if (!w.called) w.setMembership(p0) else assertEquals(p0, w.membership().status)
    }

    @When("changeMembershipStatus is called for Alex with status {string}")
    fun changemembershipstatusIsCalledForAlexWithStatus(p0: String) {
        w.invoke { w.commands.changeMembershipStatus(ChangeMembershipStatusRequest(w.sessions.session?.userId ?: w.id("anonymous"), w.id("Alex"), p0)) }
    }

    @Then("Alex's personal details and organizer certification are unchanged")
    fun alexSPersonalDetailsAndOrganizerCertificationAreUnchanged() {
        assertEquals(w.before.hikers, w.hikers.all()); assertEquals(w.before.certifications, w.certifications.all())
    }

    @Given("the caller is authenticated as a {string}")
    fun theCallerIsAuthenticatedAsA(p0: String) {
        w.authenticate(role = p0)
    }

    @Then("the request is refused because an administrator is required")
    fun theRequestIsRefusedBecauseAnAdministratorIsRequired() {
        w.refused("an administrator is required")
    }

    @Then("the request is refused because the membership status is invalid")
    fun theRequestIsRefusedBecauseTheMembershipStatusIsInvalid() {
        w.refused("the membership status is invalid")
    }

    @When("changeMembershipStatus is called for that ID with status {string}")
    fun changemembershipstatusIsCalledForThatIdWithStatus(p0: String) {
        w.invoke { w.commands.changeMembershipStatus(ChangeMembershipStatusRequest(w.sessions.session?.userId ?: w.id("anonymous"), w.id("missing-hiker"), p0)) }
    }

    @Given("the time zone is {string} and the time is {string}")
    fun theTimeZoneIsAndTheTimeIs(p0: String, p1: String) {
        w.clock.localZone = ZoneId.of(p0); w.setTime(p1)
    }

    @Given("Alex is an authenticated hiker with active membership and skill level {string}")
    fun alexIsAnAuthenticatedHikerWithActiveMembershipAndSkillLevel(p0: String) {
        w.authenticate(); val h = w.hiker(); w.hikers.save(h.copy(profile = h.profile.copy(skillLevel = p0)))
    }

    @Given("hike {string} is open with difficulty {string}, capacity {int} and {int} confirmed registration")
    fun hikeIsOpenWithDifficultyCapacityAndConfirmedRegistration(p0: String, p1: String, p2: Int, p3: Int) {
        w.seedHike(p0); val h = w.hike(); w.hikes.save(h.copy(difficulty = p1, details = h.details.copy(capacity = p2))); w.setConfirmed(p3)
    }

    @Given("its registration deadline is {string}")
    fun itsRegistrationDeadlineIs(p0: String) {
        val h = w.hike(); w.hikes.save(h.copy(details = h.details.copy(registrationDeadline = w.dateTime(p0))))
    }

    @Given("Alex has no confirmed or waiting registration for {string}")
    fun alexHasNoConfirmedOrWaitingRegistrationFor(p0: String) {
        assertTrue(w.registrations().none { it.hikerId == w.id("Alex") && it.status in setOf("CONFIRMED", "WAITLISTED") })
    }

    @When("signUpForHike is called by Alex for {string}")
    fun signupforhikeIsCalledByAlexFor(p0: String) {
        w.invoke { w.commands.signUpForHike(SignUpForHikeRequest(w.id("Alex"), w.id(p0))) }
    }

    @Then("a new registration links Alex to {string} with status {string}")
    fun aNewRegistrationLinksAlexToWithStatus(p0: String, p1: String) {
        w.successful(); val s = w.newRegistration(); assertEquals(w.id("Alex"), s.hikerId); assertEquals(w.id(p0), s.hikeId); assertEquals(p1, s.status)
    }

    @Then("its registration time is {string}")
    fun itsRegistrationTimeIs(p0: String) {
        assertEquals(OffsetDateTime.parse(p0).toInstant(), w.newRegistration().registeredAt)
    }

    @Given("the hike has {int} confirmed registrations and {int} available place")
    fun theHikeHasConfirmedRegistrationsAndAvailablePlace(p0: Int, p1: Int) {
        if (!w.called) w.setHike(count = p0, places = p1) else w.assertCounts(p0, p1)
    }

    @Then("the hike remains {string}")
    fun theHikeRemains(p0: String) {
        w.successful(); assertEquals(p0, w.hike().status)
    }

    @Then("a confirmation email is sent to Alex")
    fun aConfirmationEmailIsSentToAlex() {
        w.assertEmail("Alex", "SIGNUP_CONFIRMATION")
    }

    @Then("the new registration ID is returned")
    fun theNewRegistrationIdIsReturned() {
        assertEquals(w.newRegistration().id, w.returnedId)
    }

    @Then("Alex's new registration is {string}")
    fun alexSNewRegistrationIs(p0: String) {
        w.successful(); val s = w.newRegistration(); assertEquals(w.id("Alex"), s.hikerId); assertEquals(p0, s.status)
    }

    @Then("the hike has {int} confirmed registration(s) and no available places")
    fun theHikeHasConfirmedRegistrationsAndNoAvailablePlaces(p0: Int) {
        w.assertCounts(p0, 0)
    }

    @Then("the hike becomes {string}")
    fun theHikeBecomes(p0: String) {
        w.successful(); assertEquals(p0, w.hike().status)
    }

    @Then("Alex is recorded as the actor who caused the change to {string}")
    fun alexIsRecordedAsTheActorWhoCausedTheChangeTo(p0: String) {
        val change = w.hike().history.last(); assertEquals(p0, change.status); assertEquals(w.id("Alex"), change.sourceId); assertEquals("HIKER", change.sourceType)
    }

    @Given("the hike is full with {int} confirmed registrations")
    fun theHikeIsFullWithConfirmedRegistrations(p0: Int) {
        w.setHike(status = "FULL", count = p0, places = 0)
    }

    @Given("Sam and Taylor are waiting in that order")
    fun samAndTaylorAreWaitingInThatOrder() {
        w.setWaiting(listOf("Sam", "Taylor"))
    }

    @Then("Alex has a new {string} registration recorded at {string}")
    fun alexHasANewRegistrationRecordedAt(p0: String, p1: String) {
        w.successful(); val s = w.newRegistration(); assertEquals(w.id("Alex"), s.hikerId); assertEquals(p0, s.status); assertEquals(OffsetDateTime.parse(p1).toInstant(), s.registeredAt)
    }

    @Then("the waiting order is Sam, Taylor, Alex")
    fun theWaitingOrderIsSamTaylorAlex() {
        w.assertWaiting(listOf("Sam", "Taylor", "Alex"))
    }

    @Then("the hike remains {string} with {int} confirmed registrations")
    fun theHikeRemainsWithConfirmedRegistrations(p0: String, p1: Int) {
        w.successful(); assertEquals(p0, w.hike().status); assertEquals(p1, w.registrations("CONFIRMED").size)
    }

    @Then("Alex receives an email giving waiting position {int}")
    fun alexReceivesAnEmailGivingWaitingPosition(p0: Int) {
        w.assertEmail("Alex", "WAITLIST_CONFIRMATION", p0.toString()); assertEquals(p0, w.registrationFor("Alex").waitlistPosition)
    }

    @Given("Alex's skill level is {string}")
    fun alexSSkillLevelIs(p0: String) {
        val h = w.hiker(); w.hikers.save(h.copy(profile = h.profile.copy(skillLevel = p0)))
    }

    @Given("the hike's difficulty is {string}")
    fun theHikeSDifficultyIs(p0: String) {
        val h = w.hike(); w.hikes.save(h.copy(difficulty = p0))
    }

    @Given("Alex has no confirmed or waiting registration for the hike")
    fun alexHasNoConfirmedOrWaitingRegistrationForTheHike() {
        assertTrue(w.registrations().none { it.hikerId == w.id("Alex") && it.status in setOf("CONFIRMED", "WAITLISTED") })
    }

    @Then("Alex has a new {string} registration")
    fun alexHasANewRegistration(p0: String) {
        w.successful(); val s = w.newRegistration(); assertEquals(w.id("Alex"), s.hikerId); assertEquals(p0, s.status)
    }

    @Then("the request is refused because the hike is too difficult")
    fun theRequestIsRefusedBecauseTheHikeIsTooDifficult() {
        w.refused("the hike is too difficult")
    }

    @Then("no registration or hike data is changed")
    fun noRegistrationOrHikeDataIsChanged() {
        w.assertHikesUnchanged()
    }

    @Then("no registration email is sent")
    fun noRegistrationEmailIsSent() {
        w.assertNoEmails("SIGNUP_CONFIRMATION"); w.assertNoEmails("WAITLIST_CONFIRMATION")
    }

    @Then("the request is refused because the membership is not active")
    fun theRequestIsRefusedBecauseTheMembershipIsNotActive() {
        w.refused("the membership is not active")
    }

    @Given("the time is {string}")
    fun theTimeIs(p0: String) {
        w.setTime(p0)
    }

    @Given("the stored hike status is still {string}")
    fun theStoredHikeStatusIsStill(p0: String) {
        w.setHike(status = p0)
    }

    @Then("the request is refused because the registration deadline has been reached")
    fun theRequestIsRefusedBecauseTheRegistrationDeadlineHasBeenReached() {
        w.refused("the registration deadline has been reached")
    }

    @Given("the hike's status is {string} with {int} confirmed registrations")
    fun theHikeSStatusIsWithConfirmedRegistrations(p0: String, p1: Int) {
        w.setHike(status = p0, count = p1)
    }

    @Given("its start time is {string} and registration deadline is {string}")
    fun itsStartTimeIsAndRegistrationDeadlineIs(p0: String, p1: String) {
        val h = w.hike(); w.hikes.save(h.copy(details = h.details.copy(startsAt = w.dateTime(p0), registrationDeadline = w.dateTime(p1))))
    }

    @Then("the request is refused because the hike does not accept registrations")
    fun theRequestIsRefusedBecauseTheHikeDoesNotAcceptRegistrations() {
        w.refused("the hike does not accept registrations")
    }

    @Given("Alex already has a {string} registration for {string}")
    fun alexAlreadyHasARegistrationFor(p0: String, p1: String) {
        w.ownRegistration(status = p0)
    }

    @Then("the request is refused because Alex is already registered")
    fun theRequestIsRefusedBecauseAlexIsAlreadyRegistered() {
        w.refused("the hiker is already registered")
    }

    @Given("Alex has an old {string} registration for {string}")
    fun alexHasAnOldRegistrationFor(p0: String, p1: String) {
        w.ownRegistration(status = p0)
    }

    @Then("a different registration is created for Alex with status {string}")
    fun aDifferentRegistrationIsCreatedForAlexWithStatus(p0: String) {
        w.successful(); val s = w.newRegistration(); assertEquals(w.id("Alex"), s.hikerId); assertEquals(p0, s.status); assertNotEquals(w.selectedRegistration, s.id)
    }

    @Then("Alex's old registration remains {string} with its original registration time")
    fun alexSOldRegistrationRemainsWithItsOriginalRegistrationTime(p0: String) {
        val previous = w.before.signUps.single { it.hikerId == w.id("Alex") }; val now = w.signUps.findById(previous.id)!!; assertEquals(p0, now.status); assertEquals(previous.registeredAt, now.registeredAt)
    }

    @When("signUpForHike is called for {string}")
    fun signupforhikeIsCalledFor(p0: String) {
        w.invoke { w.commands.signUpForHike(SignUpForHikeRequest(w.id("Alex"), w.id(p0))) }
    }

    @Given("hiker Sam exists with active membership")
    fun hikerSamExistsWithActiveMembership() {
        w.seedHiker("Sam")
    }

    @When("signUpForHike is called by Alex using Sam's hiker ID for {string}")
    fun signupforhikeIsCalledByAlexUsingSamSHikerIdFor(p0: String) {
        w.invoke { w.commands.signUpForHike(SignUpForHikeRequest(w.id("Sam"), w.id(p0))) }
    }

    @Then("the request is refused because the hiker ID does not match the authenticated caller")
    fun theRequestIsRefusedBecauseTheHikerIdDoesNotMatchTheAuthenticatedCaller() {
        w.refused("the hiker ID does not match the authenticated caller")
    }

    @Given("the requested {string} ID does not exist")
    fun theRequestedIdDoesNotExist(p0: String) {
        w.unknownRecord = p0; if (p0 == "registration") w.selectedRegistration = w.id("missing-registration")
    }

    @When("signUpForHike is called with that ID")
    fun signupforhikeIsCalledWithThatId() {
        w.invoke { w.commands.signUpForHike(SignUpForHikeRequest(w.id(if (w.unknownRecord == "hiker") "missing-hiker" else "Alex"), w.id(if (w.unknownRecord == "hike") "missing-hike" else w.currentHike))) }
    }

    @Then("the request is refused because the {string} does not exist")
    fun theRequestIsRefusedBecauseTheDoesNotExist(p0: String) {
        w.refused("the $p0 does not exist")
    }

    @Given("the hike is not cancelled or finished")
    fun theHikeIsNotCancelledOrFinished() {
        w.setHike(status = "OPEN")
    }

    @Given("the hike has confirmed, waitlisted and cancelled registrations")
    fun theHikeHasConfirmedWaitlistedAndCancelledRegistrations() {
        w.setConfirmed(2); w.setWaiting(listOf("Sam")); w.addSignUp("Taylor", "CANCELLED")
    }

    @Given("the forecast contains neither rain nor snow")
    fun theForecastContainsNeitherRainNorSnow() {
        w.weather.forecast = "clear"
    }

    @When("sendHikeReminder is called with the request")
    fun sendhikereminderIsCalledWithTheRequest() {
        w.invoke { w.commands.sendHikeReminder(SendHikeReminderRequest(w.id(w.currentHike))) }
    }

    @Then("an email is sent to each confirmed participant")
    fun anEmailIsSentToEachConfirmedParticipant() {
        w.successful(); w.assertReminderRecipients(); assertTrue(w.reminders().isNotEmpty())
    }

    @Then("no reminder is sent to waitlisted or cancelled registrations")
    fun noReminderIsSentToWaitlistedOrCancelledRegistrations() {
        val excluded = w.before.signUps.filter { it.status != "CONFIRMED" }.map { it.hikerId }; assertTrue(w.reminders().none { it.recipientId in excluded })
    }

    @Then("each email gives the hike date, start time, trail and meeting point")
    fun eachEmailGivesTheHikeDateStartTimeTrailAndMeetingPoint() {
        val h = w.hike(); w.assertReminderRecipients(); w.reminders().forEach { m -> assertTrue(m.body.contains(h.details.startsAt.toLocalDate().toString())); assertTrue(m.body.contains(h.details.startsAt.toLocalTime().toString())); assertTrue(m.body.contains(h.trailName)); assertTrue(m.body.contains(h.meetingPoint)) }
    }

    @Then("each email contains no weather warning")
    fun eachEmailContainsNoWeatherWarning() {
        assertTrue(w.reminders().all { it.weatherWarning == null }); assertTrue(w.reminders().none { it.body.contains("rain", true) || it.body.contains("snow", true) })
    }

    @Given("the forecast for the hike date at the trail meeting point predicts {string}")
    fun theForecastForTheHikeDateAtTheTrailMeetingPointPredicts(p0: String) {
        w.weather.forecast = p0
    }

    @Then("each confirmed participant receives the reminder with a {string} warning")
    fun eachConfirmedParticipantReceivesTheReminderWithAWarning(p0: String) {
        w.successful(); w.assertReminderRecipients(); assertTrue(w.reminders().isNotEmpty()); w.reminders().forEach { assertEquals(p0, it.weatherWarning); assertTrue(it.body.contains(p0)) }; assertEquals(listOf(w.hike().trailId to w.hike().details.startsAt.toLocalDate()), w.weather.requests)
    }

    @Given("no weather forecast can be obtained")
    fun noWeatherForecastCanBeObtained() {
        w.weather.forecast = null
    }

    @Then("each confirmed participant receives the reminder with the hike details")
    fun eachConfirmedParticipantReceivesTheReminderWithTheHikeDetails() {
        w.successful(); w.assertReminderRecipients(); assertTrue(w.reminders().isNotEmpty())
    }

    @Then("the reminder contains no invented weather warning")
    fun theReminderContainsNoInventedWeatherWarning() {
        assertTrue(w.reminders().all { it.weatherWarning == null }); assertTrue(w.reminders().none { it.body.contains("rain", true) || it.body.contains("snow", true) })
    }

    @Given("the hike has only waitlisted or cancelled registrations")
    fun theHikeHasOnlyWaitlistedOrCancelledRegistrations() {
        w.setConfirmed(0)
    }

    @Then("no reminder email is sent")
    fun noReminderEmailIsSent() {
        w.successful(); w.assertNoEmails("HIKE_REMINDER")
    }

    @Then("no registration or hike status is changed")
    fun noRegistrationOrHikeStatusIsChanged() {
        w.assertHikesUnchanged()
    }

    @Then("the request is refused without sending a reminder")
    fun theRequestIsRefusedWithoutSendingAReminder() {
        w.refused(); w.assertNoEmails(); w.assertHikesUnchanged()
    }

    @Then("no stored hike or registration is changed")
    fun noStoredHikeOrRegistrationIsChanged() {
        w.assertHikesUnchanged()
    }

    @Then("the request is refused without sending email")
    fun theRequestIsRefusedWithoutSendingEmail() {
        w.refused(); w.assertNoEmails(); w.assertHikesUnchanged()
    }

    @Given("an approved organizer {string} is authenticated")
    fun anApprovedOrganizerIsAuthenticated(p0: String) {
        w.authenticate(p0, "ORGANIZER"); w.certifications.save(Certification(w.id("organizer-certificate"), w.id(p0), CertificationDetails("CERT01", LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), "DIFFICULT")))
    }

    @Given("their certificate is issued on {string} and expires on {string}")
    fun theirCertificateIsIssuedOnAndExpiresOn(p0: String, p1: String) {
        w.certificate["issuedOn"] = p0; w.certificate["expiresOn"] = p1; val c = w.certifications.all().first(); w.certifications.save(c.copy(details = c.details.copy(issuedOn = LocalDate.parse(p0), expiresOn = LocalDate.parse(p1))))
    }

    @Given("they can lead {string} hikes")
    fun theyCanLeadHikes(p0: String) {
        w.certificate["organizerLevel"] = p0; val c = w.certifications.all().first(); w.certifications.save(c.copy(details = c.details.copy(organizerLevel = p0)))
    }

    @Given("NCC trail {string} permits hiking, is open on {string} and has difficulty {string}")
    fun nccTrailPermitsHikingIsOpenOnAndHasDifficulty(p0: String, p1: String, p2: String) {
        val t = w.seedTrail(p0, p2); assertTrue(!LocalDate.parse(p1).isBefore(t.opensOn) && !LocalDate.parse(p1).isAfter(t.closesOn))
    }

    @Given("a create request contains:")
    fun aCreateRequestContains(table: DataTable) {
        w.create.putAll(table.asMaps().single())
    }

    @When("createHike is called with the request")
    fun createhikeIsCalledWithTheRequest() {
        w.invoke { w.commands.createHike(w.createRequest()) }; w.returnedId?.let { w.currentHike = it.toString() }
    }

    @Then("a unique hike UUID is returned")
    fun aUniqueHikeUuidIsReturned() {
        w.successful(); assertNotNull(w.returnedId); assertTrue(w.before.hikes.none { it.id == w.returnedId }); assertNotNull(w.hikes.findById(w.returnedId!!))
    }

    @Then("the hike is stored with status {string} and all requested details")
    fun theHikeIsStoredWithStatusAndAllRequestedDetails(p0: String) {
        w.successful(); val h = w.hike(); val request = w.createRequest()
        assertEquals(p0, h.status); assertEquals(request.title, h.details.title); assertEquals(request.description, h.details.description)
        assertEquals(request.startsAt, h.details.startsAt); assertEquals(request.registrationDeadline, h.details.registrationDeadline)
        assertEquals(request.expectedDurationMinutes, h.details.expectedDurationMinutes); assertEquals(request.capacity, h.details.capacity)
        assertEquals(request.organizerId, h.organizerId); assertEquals(request.trailId, h.trailId)
    }

    @Then("its difficulty and meeting point come from trail {string}")
    fun itsDifficultyAndMeetingPointComeFromTrail(p0: String) {
        val t = w.ncc.trails[p0] ?: w.trails.findById(p0)!!; assertEquals(t.difficulty, w.hike().difficulty); assertEquals(t.meetingPoint, w.hike().meetingPoint)
    }

    @Then("{string} is recorded as responsible for opening the hike")
    fun isRecordedAsResponsibleForOpeningTheHike(p0: String) {
        val change = w.hike().history.single(); assertEquals("OPEN", change.status); assertEquals(w.id(p0), change.sourceId); assertEquals("ORGANIZER", change.sourceType)
    }

    @Then("the hike has {int} available places")
    fun theHikeHasAvailablePlaces(p0: Int) {
        assertEquals(p0, w.hike().details.capacity - w.registrations("CONFIRMED").size)
    }

    @Given("the request field {string} contains {string}")
    fun theRequestFieldContains(p0: String, p1: String) {
        w.create[p0] = p1
    }

    @Then("the request is refused with a validation error")
    fun theRequestIsRefusedWithAValidationError() {
        w.refused(); assertTrue(w.rejection!!.reason.contains("invalid") || w.rejection!!.reason.contains("validation"))
    }

    @Then("no hike or lifecycle record is created")
    fun noHikeOrLifecycleRecordIsCreated() {
        assertEquals(w.before.hikes, w.hikes.all()); assertEquals(w.before.events, w.events.published)
    }

    @Then("no hike is created")
    fun noHikeIsCreated() {
        assertEquals(w.before.hikes, w.hikes.all()); assertEquals(w.before.events, w.events.published)
    }

    @Given("trail {string} is {string}")
    fun trailIs(p0: String, p1: String) {
        val t = w.ncc.trails.getValue(p0)
        when (p1) {
            "absent from the NCC trail information" -> w.ncc.trails.remove(p0)
            "a trail where hiking is not permitted" -> w.ncc.trails[p0] = t.copy(hikingPermitted = false)
            "outside its opening season on the hike date" -> w.ncc.trails[p0] = t.copy(closesOn = LocalDate.parse("2026-10-30"))
            else -> error("Unknown trail condition: $p1")
        }
    }

    @Given("the certificate is issued on {string} and expires on {string}")
    fun theCertificateIsIssuedOnAndExpiresOn(p0: String, p1: String) {
        w.certificate["issuedOn"] = p0; w.certificate["expiresOn"] = p1; val c = w.certifications.all().first(); w.certifications.save(c.copy(details = c.details.copy(issuedOn = LocalDate.parse(p0), expiresOn = LocalDate.parse(p1))))
    }

    @Then("the result is {string}")
    fun theResultIs(p0: String) {
        if (p0 == "accepted") { w.successful(); assertNotNull(w.returnedId) } else { assertEquals("refused", p0); w.refused() }
    }

    @Then("a refused request creates no hike")
    fun aRefusedRequestCreatesNoHike() {
        if (w.rejection != null) assertEquals(w.before.hikes, w.hikes.all())
    }

    @Given("the organizer can lead only {string} hikes")
    fun theOrganizerCanLeadOnlyHikes(p0: String) {
        w.certificate["organizerLevel"] = p0; val c = w.certifications.all().first(); w.certifications.save(c.copy(details = c.details.copy(organizerLevel = p0)))
    }

    @Given("the registration deadline is {string}")
    fun theRegistrationDeadlineIs(p0: String) {
        w.create["registrationDeadline"] = p0
    }

    @Given("the NCC service is unavailable")
    fun theNccServiceIsUnavailable() {
        w.ncc.available = false
    }

    @Given("stored NCC information for {string} includes its hiking permission, difficulty and opening season")
    fun storedNccInformationForIncludesItsHikingPermissionDifficultyAndOpeningSeason(p0: String) {
        w.trails.save(w.ncc.trails.getValue(p0))
    }

    @Then("the hike is created using that stored trail information")
    fun theHikeIsCreatedUsingThatStoredTrailInformation() {
        w.successful(); val t = w.before.trails.single { it.id == w.create["trailId"] }; assertEquals(t.id, w.hike().trailId); assertEquals(t.difficulty, w.hike().difficulty); assertEquals(t.meetingPoint, w.hike().meetingPoint)
    }

    @Given("no stored NCC information exists for {string}")
    fun noStoredNccInformationExistsFor(p0: String) {
        w.trails.entries.remove(p0)
    }

    @Then("the request is refused without creating a hike")
    fun theRequestIsRefusedWithoutCreatingAHike() {
        w.refused(); w.assertHikesUnchanged()
    }

    @Then("unrelated system functions remain available")
    fun unrelatedSystemFunctionsRemainAvailable() {
        assertNotNull(w.commands.browseHike(BrowseHikeRequest()))
    }

    @Given("the system contains:")
    fun theSystemContains(table: DataTable) {
        table.asMaps().forEach { row ->
            val alias = row.getValue("hikeId"); w.seedHike(alias)
            val h = w.hike(); val start = LocalDate.parse(row.getValue("date")).atTime(10, 0)
            w.hikes.save(h.copy(trailName = row.getValue("trailName"), difficulty = row.getValue("difficulty"), status = row.getValue("status"), details = h.details.copy(startsAt = start, registrationDeadline = LocalDateTime.now(w.clock).plusDays(1), capacity = row.getValue("remainingPlaces").toInt())))
        }; w.currentHike = "hike-1"
    }

    @Given("each open hike has a registration deadline later than the current time")
    fun eachOpenHikeHasARegistrationDeadlineLaterThanTheCurrentTime() {
        assertTrue(w.hikes.all().filter { it.status == "OPEN" }.all { it.details.registrationDeadline.isAfter(LocalDateTime.now(w.clock)) })
    }

    @Given("the request has no filters and no hiker identity")
    fun theRequestHasNoFiltersAndNoHikerIdentity() {
        w.browse = BrowseHikeRequest()
    }

    @When("browseHike is called with the request")
    fun browsehikeIsCalledWithTheRequest() {
        w.invoke { w.commands.browseHike(w.browse) }
    }

    @Then("the returned hike IDs are {string} in that order")
    fun theReturnedHikeIdsAreInThatOrder(p0: String) {
        w.successful(); assertEquals(p0.split(",").map { w.id(it.trim()) }, w.results.map { it.hikeId })
    }

    @Then("each result includes the hike details, organizer, trail difficulty and remaining places")
    fun eachResultIncludesTheHikeDetailsOrganizerTrailDifficultyAndRemainingPlaces() {
        w.results.forEach { result ->
            val h = w.hikes.findById(result.hikeId)!!
            assertEquals(h.details.title, result.title); assertEquals(h.details.description, result.description)
            assertEquals(h.trailId, result.trailId); assertEquals(h.trailName, result.trailName); assertEquals(h.difficulty, result.difficulty)
            assertEquals(h.details.startsAt, result.startsAt); assertEquals(h.details.registrationDeadline, result.registrationDeadline)
            assertEquals(h.details.expectedDurationMinutes, result.expectedDurationMinutes); assertEquals(h.details.capacity, result.capacity)
            assertEquals(h.organizerId, result.organizerId); assertTrue(result.organizerName.isNotBlank())
            assertEquals(h.details.capacity - w.signUps.all().count { it.hikeId == h.id && it.status == "CONFIRMED" }, result.remainingPlaces)
        }
    }

    @Then("matchesHikerSkill is absent for a visitor")
    fun matcheshikerskillIsAbsentForAVisitor() {
        assertTrue(w.results.all { it.matchesHikerSkill == null })
    }

    @Then("no hike, registration or lifecycle history is changed")
    fun noHikeRegistrationOrLifecycleHistoryIsChanged() {
        w.assertHikesUnchanged()
    }

    @Given("the request sets {string} to {string}")
    fun theRequestSetsTo(p0: String, p1: String) {
        w.browse = when (p0) {
            "trailName" -> w.browse.copy(trailName = p1)
            "date" -> w.browse.copy(date = LocalDate.parse(p1))
            "difficulty" -> w.browse.copy(difficulty = p1)
            else -> error("Unknown filter: $p0")
        }
    }

    @Then("the returned hike IDs are {string} in date order")
    fun theReturnedHikeIdsAreInDateOrder(p0: String) {
        w.successful(); assertEquals(p0.split(",").map { w.id(it.trim()) }, w.results.map { it.hikeId })
    }

    @Given("the request specifies trail {string}, date {string} and difficulty {string}")
    fun theRequestSpecifiesTrailDateAndDifficulty(p0: String, p1: String, p2: String) {
        w.browse = BrowseHikeRequest(p0, LocalDate.parse(p1), p2)
    }

    @Then("only {string} is returned")
    fun onlyIsReturned(p0: String) {
        w.successful(); assertEquals(listOf(w.id(p0)), w.results.map { it.hikeId })
    }

    @Given("the request specifies trail {string}")
    fun theRequestSpecifiesTrail(p0: String) {
        w.browse = w.browse.copy(trailName = p0)
    }

    @Then("an empty list is returned without an error")
    fun anEmptyListIsReturnedWithoutAnError() {
        w.successful(); assertTrue(w.results.isEmpty())
    }

    @Given("the authenticated hiker has skill level {string}")
    fun theAuthenticatedHikerHasSkillLevel(p0: String) {
        w.authenticate(); val h = w.hiker(); w.hikers.save(h.copy(profile = h.profile.copy(skillLevel = p0)))
    }

    @Given("the request uses that authenticated hiker identity")
    fun theRequestUsesThatAuthenticatedHikerIdentity() {
        w.browse = w.browse.copy(hikerId = w.sessions.session!!.hikerId)
    }

    @Then("{string}, {string} and {string} have matchesHikerSkill set to true")
    fun andHaveMatcheshikerskillSetToTrue(p0: String, p1: String, p2: String) {
        listOf(p0, p1, p2).forEach { alias -> assertEquals(true, w.results.single { it.hikeId == w.id(alias) }.matchesHikerSkill) }
    }

    @Then("{string} has matchesHikerSkill set to false")
    fun hasMatcheshikerskillSetToFalse(p0: String) {
        assertEquals(false, w.results.single { it.hikeId == w.id(p0) }.matchesHikerSkill)
    }

    @Then("no non-open hike is returned")
    fun noNonOpenHikeIsReturned() {
        assertTrue(w.results.all { w.hikes.findById(it.hikeId)!!.status == "OPEN" })
    }

    @Given("the request claims a hiker identity different from the authenticated session")
    fun theRequestClaimsAHikerIdentityDifferentFromTheAuthenticatedSession() {
        w.authenticate(); w.seedHiker("Sam"); w.browse = w.browse.copy(hikerId = w.id("Sam"))
    }

    @Then("the request is refused without revealing that hiker's profile")
    fun theRequestIsRefusedWithoutRevealingThatHikerSProfile() {
        w.refused(); assertTrue(w.results.isEmpty()); w.assertHikersUnchanged()
    }

    @Given("hike {string} still has stored status {string}")
    fun hikeStillHasStoredStatus(p0: String, p1: String) {
        w.currentHike = p0; w.setHike(status = p1)
    }

    @Given("its registration deadline has already been reached")
    fun itsRegistrationDeadlineHasAlreadyBeenReached() {
        val h = w.hike(); w.hikes.save(h.copy(details = h.details.copy(registrationDeadline = LocalDateTime.now(w.clock))))
    }

    @When("browseHike is called without filters")
    fun browsehikeIsCalledWithoutFilters() {
        w.invoke { w.commands.browseHike(BrowseHikeRequest()) }
    }

    @Then("{string} is not returned as an open hike")
    fun isNotReturnedAsAnOpenHike(p0: String) {
        w.successful(); assertTrue(w.results.none { it.hikeId == w.id(p0) })
    }

    @Given("the request difficulty is {string}")
    fun theRequestDifficultyIs(p0: String) {
        w.browse = w.browse.copy(difficulty = p0)
    }

    @Given("hiker Alex exists with no organizer certification")
    fun hikerAlexExistsWithNoOrganizerCertification() {
        w.seedHiker()
    }

    @Given("the certification details are:")
    fun theCertificationDetailsAre(table: DataTable) {
        w.certificate.putAll(table.asMaps().associate { it.getValue("field") to it.getValue("value") })
    }

    @When("recordOrganizerCertification is called for Alex with these details")
    fun recordorganizercertificationIsCalledForAlexWithTheseDetails() {
        w.invoke { w.commands.recordOrganizerCertification(w.certificationRequest(w.id("Alex"))) }
    }

    @Then("Alex has certification {string} issued on {string} and expiring on {string}")
    fun alexHasCertificationIssuedOnAndExpiringOn(p0: String, p1: String, p2: String) {
        w.successful(); val c = w.certifications.all().single { it.hikerId == w.id("Alex") }.details; assertEquals(p0, c.number); assertEquals(LocalDate.parse(p1), c.issuedOn); assertEquals(LocalDate.parse(p2), c.expiresOn)
    }

    @Then("Alex's organizer level is {string}")
    fun alexSOrganizerLevelIs(p0: String) {
        assertEquals(p0, w.certifications.all().single { it.hikerId == w.id("Alex") }.details.organizerLevel)
    }

    @Then("Alex is an approved hiking organizer")
    fun alexIsAnApprovedHikingOrganizer() {
        assertTrue("ORGANIZER" in w.accounts.all().single { it.hikerId == w.id("Alex") }.roles)
    }

    @Then("Alex's personal details and membership status are unchanged")
    fun alexSPersonalDetailsAndMembershipStatusAreUnchanged() {
        assertEquals(w.before.hikers, w.hikers.all()); assertEquals(w.before.memberships, w.memberships.all())
    }

    @Then("no certification or organizer approval is recorded")
    fun noCertificationOrOrganizerApprovalIsRecorded() {
        assertEquals(w.before.certifications, w.certifications.all()); assertEquals(w.before.accounts, w.accounts.all())
    }

    @Given("the certification field {string} is {string}")
    fun theCertificationFieldIs(p0: String, p1: String) {
        w.certificate[p0] = p1
    }

    @Then("the request is refused because the certification details are invalid")
    fun theRequestIsRefusedBecauseTheCertificationDetailsAreInvalid() {
        w.refused("the certification details are invalid")
    }

    @When("recordOrganizerCertification is called for that ID with these details")
    fun recordorganizercertificationIsCalledForThatIdWithTheseDetails() {
        w.invoke { w.commands.recordOrganizerCertification(w.certificationRequest(w.id("missing-hiker"))) }
    }

    @Given("Alex has valid registration details with email {string} and birth date {string}")
    fun alexHasValidRegistrationDetailsWithEmailAndBirthDate(p0: String, p1: String) {
        w.registration["email"] = p0; w.registration["dateOfBirth"] = p1
    }

    @Given("invitation code {string} is valid and unused")
    fun invitationCodeIsValidAndUnused(p0: String) {
        w.invitations.save(InvitationCode(w.id(p0), p0))
    }

    @Given("no hiker uses {string}")
    fun noHikerUses(p0: String) {
        assertTrue(w.hikers.all().none { it.profile.email == p0 })
    }

    @Given("Alex accepts the liability waiver")
    fun alexAcceptsTheLiabilityWaiver() {
        w.registration["waiverAccepted"] = "true"; w.registration["legalGuardianName"] = ""
    }

    @When("registerHiker is called with Alex's details and code {string}")
    fun registerhikerIsCalledWithAlexSDetailsAndCode(p0: String) {
        w.invoke { w.commands.registerHiker(w.registrationRequest(p0)) }
    }

    @Then("a new hiker is stored with Alex's personal details and emergency contact")
    fun aNewHikerIsStoredWithAlexSPersonalDetailsAndEmergencyContact() {
        w.successful(); assertEquals(w.profileFrom(w.registration), w.newHiker().profile)
    }

    @Then("the hiker's membership status is {string}")
    fun theHikerSMembershipStatusIs(p0: String) {
        assertEquals(p0, w.memberships.all().single { it.hikerId == w.newHiker().id }.status)
    }

    @Then("the waiver acceptance is recorded")
    fun theWaiverAcceptanceIsRecorded() {
        val waiver = w.newHiker().waiver; assertTrue(waiver.accepted); assertEquals(w.clock.instant(), waiver.acceptedAt)
    }

    @Then("invitation code {string} is marked as used")
    fun invitationCodeIsMarkedAsUsed(p0: String) {
        val code = w.invitations.all().single { it.code == p0 }; assertEquals(w.newHiker().accountId, code.usedBy); assertEquals(w.clock.instant(), code.usedAt)
    }

    @Then("the new hiker ID is returned")
    fun theNewHikerIdIsReturned() {
        assertEquals(w.newHiker().id, w.returnedId)
    }

    @Given("Alex's birth date is {string}")
    fun alexSBirthDateIs(p0: String) {
        w.registration["dateOfBirth"] = p0
    }

    @Given("Alex's legal guardian accepts the waiver and provides the name {string}")
    fun alexSLegalGuardianAcceptsTheWaiverAndProvidesTheName(p0: String) {
        w.registration["waiverAccepted"] = "true"; w.registration["legalGuardianName"] = p0
    }

    @Then("a new hiker is stored with membership status {string}")
    fun aNewHikerIsStoredWithMembershipStatus(p0: String) {
        w.successful(); val h = w.newHiker(); assertEquals(p0, w.memberships.all().single { it.hikerId == h.id }.status)
    }

    @Then("the guardian's name and waiver acceptance are recorded")
    fun theGuardianSNameAndWaiverAcceptanceAreRecorded() {
        val waiver = w.newHiker().waiver; assertTrue(waiver.accepted); assertEquals(w.registration["legalGuardianName"], waiver.guardianName); assertEquals(w.clock.instant(), waiver.acceptedAt)
    }

    @Given("Alex accepts the waiver without providing a guardian's name")
    fun alexAcceptsTheWaiverWithoutProvidingAGuardianSName() {
        w.registration["waiverAccepted"] = "true"; w.registration["legalGuardianName"] = ""
    }

    @Given("invitation code {string} has already been used")
    fun invitationCodeHasAlreadyBeenUsed(p0: String) {
        w.invitations.save(InvitationCode(w.id(p0), p0, w.id("previous-account"), w.clock.instant().minusSeconds(86400)))
    }

    @Given("no invitation code {string} exists")
    fun noInvitationCodeExists(p0: String) {
        w.invitations.entries.entries.removeIf { it.value.code == p0 }
    }

    @Then("the request is refused because the invitation code is unavailable")
    fun theRequestIsRefusedBecauseTheInvitationCodeIsUnavailable() {
        w.refused("the invitation code is unavailable")
    }

    @Then("no hiker is created")
    fun noHikerIsCreated() {
        w.assertHikersUnchanged()
    }

    @Then("no invitation code changes status")
    fun noInvitationCodeChangesStatus() {
        assertEquals(w.before.invitations, w.invitations.all())
    }

    @Given("another hiker uses {string}")
    fun anotherHikerUses(p0: String) {
        val h = w.seedHiker("Sam"); w.hikers.save(h.copy(profile = h.profile.copy(contact = h.profile.contact.copy(email = p0))))
    }

    @Then("no hiker is created or changed")
    fun noHikerIsCreatedOrChanged() {
        w.assertHikersUnchanged()
    }

    @Then("invitation code {string} remains unused")
    fun invitationCodeRemainsUnused(p0: String) {
        val code = w.invitations.all().single { it.code == p0 }; assertNull(code.usedBy); assertNull(code.usedAt)
    }

    @Given("the registration field {string} is {string}")
    fun theRegistrationFieldIs(p0: String, p1: String) {
        w.registration[p0] = p1
    }

    @Then("the request is refused because the registration details are invalid")
    fun theRequestIsRefusedBecauseTheRegistrationDetailsAreInvalid() {
        w.refused("the registration details are invalid")
    }

    @Given("Alex has not accepted the liability waiver")
    fun alexHasNotAcceptedTheLiabilityWaiver() {
        w.registration["waiverAccepted"] = "false"
    }

    @Then("the request is refused because the waiver has not been accepted")
    fun theRequestIsRefusedBecauseTheWaiverHasNotBeenAccepted() {
        w.refused("the waiver has not been accepted")
    }

    @Given("the guardian's waiver acceptance is {string}")
    fun theGuardianSWaiverAcceptanceIs(p0: String) {
        w.registration["waiverAccepted"] = p0
    }

    @Given("the guardian's name is {string}")
    fun theGuardianSNameIs(p0: String) {
        w.registration["legalGuardianName"] = p0
    }

    @Then("the request is refused because guardian consent is incomplete")
    fun theRequestIsRefusedBecauseGuardianConsentIsIncomplete() {
        w.refused("guardian consent is incomplete")
    }

    @Given("Alex is an authenticated hiker")
    fun alexIsAnAuthenticatedHiker() {
        w.authenticate()
    }

    @Given("hike {string} is full with capacity {int} and {int} confirmed registrations")
    fun hikeIsFullWithCapacityAndConfirmedRegistrations(p0: String, p1: Int, p2: Int) {
        w.seedHike(p0); val h = w.hike(); w.hikes.save(h.copy(status = "FULL", details = h.details.copy(capacity = p1))); w.setConfirmed(p2)
    }

    @Given("Alex owns one of the confirmed registrations for {string}")
    fun alexOwnsOneOfTheConfirmedRegistrationsFor(p0: String) {
        w.ownRegistration()
    }

    @When("cancelSignUp is called by Alex for Alex's registration")
    fun cancelsignupIsCalledByAlexForAlexSRegistration() {
        w.invoke { w.commands.cancelSignUp(CancelSignUpRequest(w.id("Alex"), w.selectedRegistration)) }
    }

    @Then("Alex's registration becomes {string} and keeps its original registration time")
    fun alexSRegistrationBecomesAndKeepsItsOriginalRegistrationTime(p0: String) {
        w.successful(); val s = w.signUps.findById(w.selectedRegistration)!!; assertEquals(p0, s.status); assertEquals(w.before.signUps.single { it.id == s.id }.registeredAt, s.registeredAt)
    }

    @Then("Sam's registration becomes {string}")
    fun samSRegistrationBecomes(p0: String) {
        assertEquals(p0, w.registrationFor("Sam").status)
    }

    @Then("Taylor is now first on the waiting list")
    fun taylorIsNowFirstOnTheWaitingList() {
        assertEquals(w.id("Taylor"), w.waiting().first().hikerId)
    }

    @Then("Sam receives an email confirming the place")
    fun samReceivesAnEmailConfirmingThePlace() {
        w.assertEmail("Sam", "PROMOTION")
    }

    @Given("no hikers are waiting")
    fun noHikersAreWaiting() {
        w.setWaiting(emptyList())
    }

    @Given("Alex has a {string} registration for {string}")
    fun alexHasARegistrationFor(p0: String, p1: String) {
        w.ownRegistration(status = p0)
    }

    @Given("the waiting order is Sam, Alex, Taylor")
    fun theWaitingOrderIsSamAlexTaylor() {
        w.setWaiting(listOf("Sam", "Alex", "Taylor"))
    }

    @Then("the waiting order is Sam, Taylor")
    fun theWaitingOrderIsSamTaylor() {
        w.assertWaiting(listOf("Sam", "Taylor"))
    }

    @Then("no waiting registration becomes {string}")
    fun noWaitingRegistrationBecomes(p0: String) {
        val waitingIds = w.before.signUps.filter { it.status == "WAITLISTED" }.map { it.id }; assertTrue(waitingIds.none { w.signUps.findById(it)?.status == p0 })
    }

    @Given("the hike is {string} with {int} confirmed registrations and {int} available place")
    fun theHikeIsWithConfirmedRegistrationsAndAvailablePlace(p0: String, p1: Int, p2: Int) {
        w.setHike(status = p0, count = p1, places = p2)
    }

    @Given("Alex owns one of those confirmed registrations")
    fun alexOwnsOneOfThoseConfirmedRegistrations() {
        w.ownRegistration()
    }

    @Then("Alex's registration becomes {string}")
    fun alexSRegistrationBecomes(p0: String) {
        w.successful(); assertEquals(p0, w.registrationFor("Alex").status)
    }

    @Then("the hike remains {string} with {int} confirmed registration and {int} available places")
    fun theHikeRemainsWithConfirmedRegistrationAndAvailablePlaces(p0: String, p1: Int, p2: Int) {
        w.successful(); assertEquals(p0, w.hike().status); w.assertCounts(p1, p2)
    }

    @Then("the hike becomes {string} with {int} available place")
    fun theHikeBecomesWithAvailablePlace(p0: String, p1: Int) {
        w.successful(); assertEquals(p0, w.hike().status); w.assertCounts(w.hike().details.capacity - p1, p1)
    }

    @Then("no registration, waiting order or hike data is changed")
    fun noRegistrationWaitingOrderOrHikeDataIsChanged() {
        w.assertHikesUnchanged()
    }

    @Then("no place confirmation email is sent")
    fun noPlaceConfirmationEmailIsSent() {
        w.assertNoEmails("PROMOTION")
    }

    @Given("Alex owns a {string} registration for {string}")
    fun alexOwnsARegistrationFor(p0: String, p1: String) {
        w.ownRegistration(status = p0)
    }

    @Then("the request is refused because the hike no longer accepts cancellations")
    fun theRequestIsRefusedBecauseTheHikeNoLongerAcceptsCancellations() {
        w.refused("the hike no longer accepts cancellations")
    }

    @Given("Sam owns the selected registration for {string}")
    fun samOwnsTheSelectedRegistrationFor(p0: String) {
        w.ownRegistration("Sam")
    }

    @When("cancelSignUp is called by Alex for Sam's registration")
    fun cancelsignupIsCalledByAlexForSamSRegistration() {
        w.invoke { w.commands.cancelSignUp(CancelSignUpRequest(w.id("Alex"), w.selectedRegistration)) }
    }

    @Then("the request is refused because the registration belongs to another hiker")
    fun theRequestIsRefusedBecauseTheRegistrationBelongsToAnotherHiker() {
        w.refused("the registration belongs to another hiker")
    }

    @When("cancelSignUp is called by Alex for that registration")
    fun cancelsignupIsCalledByAlexForThatRegistration() {
        w.invoke { w.commands.cancelSignUp(CancelSignUpRequest(w.id("Alex"), w.selectedRegistration)) }
    }

    @Then("the request is refused because the registration is already cancelled")
    fun theRequestIsRefusedBecauseTheRegistrationIsAlreadyCancelled() {
        w.refused("the registration is already cancelled")
    }

    @When("cancelSignUp is called for Alex's registration")
    fun cancelsignupIsCalledForAlexSRegistration() {
        w.invoke { w.commands.cancelSignUp(CancelSignUpRequest(w.id("Alex"), w.selectedRegistration)) }
    }

    @Given("the requested registration ID does not exist")
    fun theRequestedRegistrationIdDoesNotExist() {
        w.unknownRecord = "registration"; w.selectedRegistration = w.id("missing-registration")
    }

    @When("cancelSignUp is called by Alex for that ID")
    fun cancelsignupIsCalledByAlexForThatId() {
        w.invoke { w.commands.cancelSignUp(CancelSignUpRequest(w.id("Alex"), w.selectedRegistration)) }
    }

    @Then("the request is refused because the registration does not exist")
    fun theRequestIsRefusedBecauseTheRegistrationDoesNotExist() {
        w.refused("the registration does not exist")
    }
}
