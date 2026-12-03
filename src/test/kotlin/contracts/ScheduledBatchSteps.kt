package contracts

import application.usecases.implementation.CloseSummary
import application.usecases.implementation.ReminderSummary
import io.cucumber.java.en.Given
import io.cucumber.java.en.When
import io.cucumber.java.en.Then
import org.junit.jupiter.api.Assertions.*
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ScheduledBatchSteps {
    private val w = ContractWorld()
    private var closureResults = emptyList<CloseSummary>()
    private var reminderResults = emptyList<ReminderSummary>()
    private lateinit var batchTime: Instant

    @Given("the batch caller is an authorized system task at Ottawa time {string} using a UTC clock")
    fun authorize(time: String) {
        w.sessions.session = application.services.Session(w.id("scheduled-task"), null, "SYSTEM_TASK")
        setTime(time)
    }

    @Given("the batch clock advances to Ottawa time {string}")
    fun setTime(time: String) {
        w.clock.localZone = ZoneId.of("America/Toronto")
        w.setTime(time)
        w.clock.localZone = ZoneId.of("UTC")
    }

    private fun fixtures() {
        listOf("open" to "OPEN", "full" to "FULL", "closed" to "CLOSED", "cancelled" to "CANCELLED", "finished" to "FINISHED", "later" to "OPEN").forEach { (name, status) ->
            val h = w.seedHike(name)
            val start = LocalDateTime.parse(if (name == "later") "2026-11-02T10:00" else "2026-10-31T10:00")
            w.hikes.save(h.copy(status = status, details = h.details.copy(startsAt = start, registrationDeadline = start.minusDays(1))))
            w.setConfirmed(if (status == "FULL") 3 else 1)
            w.setWaiting(listOf("waiting-$name"))
        }
    }

    @Given("there are hikes with expired and future deadlines and terminal statuses")
    fun closureFixtures() { fixtures() }

    @Given("there are hikes on different dates with different statuses")
    fun reminderFixtures() { fixtures() }

    @Given("batch email delivery is {string}")
    fun emailDelivery(state: String) { w.email.available = state == "available" }

    @When("the closure batch runs twice")
    fun closeTwice() {
        batchTime = w.clock.instant()
        w.invoke { closureResults = List(2) { w.commands.closeExpiredHikes() } }
    }

    @Then("only the expired open and full hikes are closed once")
    fun checkClosures() {
        w.successful()
        val eligible = w.before.hikes.filter { it.status in setOf("OPEN", "FULL") && !batchTime.atZone(ZoneId.of("America/Toronto")).toLocalDateTime().isBefore(it.details.registrationDeadline) }
        assertEquals(eligible.map { it.id }.toSet(), closureResults.first().closedHikeIds.toSet())
        assertTrue(closureResults.last().closedHikeIds.isEmpty())
        assertEquals(2, eligible.size)
        w.hikes.all().forEach { hike ->
            val old = w.before.hikes.single { it.id == hike.id }
            if (old in eligible) {
                assertEquals("CLOSED", hike.status)
                assertEquals(old.history.size + 1, hike.history.size)
                val change = hike.history.last()
                assertEquals(batchTime, change.at)
                assertEquals(w.id("scheduled-task"), change.sourceId)
                assertEquals("SYSTEM_TASK", change.sourceType)
            } else assertEquals(old, hike)
        }
        assertEquals(eligible.map { "HikeClosed" to it.id }.toSet(), w.events.published.map { it.name to it.aggregateId }.toSet())
        assertEquals(eligible.size, w.events.published.size)
        assertTrue(w.events.published.all { it.at == batchTime })
        assertEquals(w.before.copy(hikes = w.hikes.all(), events = w.events.published), w.snapshot())
    }

    @When("the reminder batch runs twice")
    fun remindTwice() { remindAt(w.clock.instant()) }

    @When("the reminder batch runs twice for Ottawa time {string}")
    fun remindWithTimestamp(text: String) { remindAt(LocalDateTime.parse(text).atZone(ZoneId.of("America/Toronto")).toInstant()) }

    private fun remindAt(at: Instant) {
        batchTime = at
        w.invoke { reminderResults = List(2) { w.commands.sendRemindersForTomorrow(at) } }
    }

    @Then("each eligible participant has one reminder with status {string}")
    fun checkReminders(status: String) {
        w.successful()
        val tomorrow = batchTime.atZone(ZoneId.of("America/Toronto")).toLocalDate().plusDays(1)
        val hikes = w.before.hikes.filter { it.details.startsAt.toLocalDate() == tomorrow && it.status !in setOf("CANCELLED", "FINISHED") }
        val registrations = w.before.signUps.filter { s -> s.status == "CONFIRMED" && hikes.any { it.id == s.hikeId } }
        val notifications = w.notifications.all()
        assertEquals(5, registrations.size)
        assertEquals(registrations.map { it.hikeId to it.hikerId }.toSet(), notifications.map { it.hikeId to it.recipientId }.toSet())
        assertEquals(registrations.size, notifications.size)
        assertTrue(notifications.all { it.type == "HIKE_REMINDER" && it.status == status && it.createdAt == batchTime && it.sentAt == (if (status == "SENT") batchTime else null) })
        assertEquals(ReminderSummary(if (status == "SENT") 5 else 0, if (status == "PENDING") 5 else 0), reminderResults.first())
        assertEquals(ReminderSummary(0, 0), reminderResults.last())
        assertEquals(if (status == "SENT") notifications.map { it.id }.toSet() else emptySet(), w.email.sent.map { it.id }.toSet())
        val eventName = if (status == "SENT") "NotificationSent" else "NotificationQueued"
        assertEquals(notifications.map { eventName to it.id }.toSet(), w.events.published.map { it.name to it.aggregateId }.toSet())
        assertEquals(notifications.size, w.events.published.size)
        assertTrue(w.events.published.all { it.at == batchTime })
        assertEquals(hikes.size, w.weather.requests.size)
        assertTrue(w.weather.requests.all { it.second == tomorrow })
        assertEquals(w.before.copy(notifications = notifications, emails = w.email.sent, events = w.events.published), w.snapshot())
    }

    @When("the unauthorized {string} batch is called")
    fun unauthorized(operation: String) {
        w.sessions.session = application.services.Session(w.id("ordinary-user"), null, "HIKER")
        w.invoke { if (operation == "closure") w.commands.closeExpiredHikes() else w.commands.sendRemindersForTomorrow() }
    }

    @Then("the batch is refused without any changes or external calls")
    fun refused() { w.refused(); w.assertUnchanged(); assertTrue(w.weather.requests.isEmpty()) }

    @When("both batches run without any hikes")
    fun emptyBatches() {
        w.invoke { closureResults = listOf(w.commands.closeExpiredHikes()); reminderResults = listOf(w.commands.sendRemindersForTomorrow()) }
    }

    @Then("both summaries are empty and no changes are made")
    fun emptyResults() {
        w.successful()
        assertTrue(closureResults.single().closedHikeIds.isEmpty())
        assertEquals(ReminderSummary(0, 0), reminderResults.single())
        w.assertUnchanged()
        assertTrue(w.weather.requests.isEmpty())
    }
}
