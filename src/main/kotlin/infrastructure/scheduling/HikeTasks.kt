package infrastructure.scheduling

import application.usecases.implementation.CarHmsFacade
import application.usecases.implementation.CloseSummary
import application.usecases.implementation.ReminderSummary
import infrastructure.persistence.CommandTransactions
import infrastructure.security.WebSessionProvider
import org.springframework.scheduling.annotation.Scheduled
import java.time.Clock
import java.time.Instant

class HikeTasks(
    private val commands: CarHmsFacade,
    private val transactions: CommandTransactions,
    private val sessions: WebSessionProvider,
    private val clock: Clock,
) {
    fun closeHikes(now: Instant = clock.instant()): CloseSummary = sessions.asSystem {
        transactions.write {
            val closed = commands.closeExpiredHikes(now)
            commands.finishPastHikes(now)
            closed
        }
    }

    fun sendReminders(now: Instant = clock.instant()): ReminderSummary = sessions.asSystem {
        transactions.write { commands.sendRemindersForTomorrow(now) }
    }

    fun retryEmail(now: Instant = clock.instant()): Int = sessions.asSystem {
        transactions.write { commands.retryPendingNotifications(now) }
    }
}

class AutomaticHikeTasks(private val tasks: HikeTasks) {
    @Scheduled(initialDelayString = "\${carhms.lifecycle-start-ms:1000}", fixedDelayString = "\${carhms.lifecycle-delay-ms:30000}")
    fun updateHikes() {
        tasks.closeHikes()
    }

    @Scheduled(initialDelayString = "\${carhms.reminder-start-ms:2000}", fixedDelayString = "\${carhms.reminder-delay-ms:300000}")
    fun remindHikers() {
        tasks.sendReminders()
    }

    @Scheduled(initialDelayString = "\${carhms.retry-start-ms:3000}", fixedDelayString = "\${carhms.retry-delay-ms:60000}")
    fun retryNotifications() {
        tasks.retryEmail()
    }
}
