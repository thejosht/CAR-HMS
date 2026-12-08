package infrastructure.web

import domain.shared.RejectionKind
import domain.shared.RequestRejected
import infrastructure.scheduling.HikeTasks
import infrastructure.security.WebSessionProvider
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.web.bind.annotation.*
import java.time.Clock
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId

data class DemoTimeInput(val now: Instant? = null)

@RestController
@RequestMapping("/api/admin/demo")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "carhms", name = ["domain-enabled", "persistence-enabled", "demo-mode"], havingValue = "true")
class DemoTaskController(private val tasks: HikeTasks, private val sessions: WebSessionProvider, private val clock: Clock) {
    @PostMapping("/close-hikes")
    fun closeHikes(@RequestBody(required = false) input: DemoTimeInput?) = tasks.closeHikes(taskTime(input))

    @PostMapping("/send-reminders")
    fun sendReminders(@RequestBody(required = false) input: DemoTimeInput?) = tasks.sendReminders(taskTime(input))

    private fun taskTime(input: DemoTimeInput?): Instant {
        if (sessions.current()?.role != "ADMIN") throw RequestRejected("an administrator is required", RejectionKind.FORBIDDEN)
        val time = input?.now ?: clock.instant()
        val year = try {
            time.atZone(ZoneId.of("America/Toronto")).year
        } catch (_: DateTimeException) {
            throw RequestRejected("the time is invalid")
        }
        if (year !in 1..9998) throw RequestRejected("the time is invalid")
        return time
    }
}
