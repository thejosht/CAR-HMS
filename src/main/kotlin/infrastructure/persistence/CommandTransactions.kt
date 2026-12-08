package infrastructure.persistence

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate

class CommandTransactions(manager: PlatformTransactionManager, private val jdbc: JdbcTemplate) {
    private val writes = TransactionTemplate(manager)
    private val reads = TransactionTemplate(manager).apply {
        isReadOnly = true
        isolationLevel = TransactionDefinition.ISOLATION_REPEATABLE_READ
    }

    fun <T : Any> write(action: () -> T): T = requireNotNull(writes.execute {
        // Keep concurrent writes from taking the same place or invitation code.
        jdbc.execute("SELECT pg_advisory_xact_lock(73421001)")
        action()
    })

    fun <T : Any> read(action: () -> T): T = requireNotNull(reads.execute { action() })
}
