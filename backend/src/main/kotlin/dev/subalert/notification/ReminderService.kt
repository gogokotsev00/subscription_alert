package dev.subalert.notification

import dev.subalert.config.AppProperties
import dev.subalert.item.RecurringItem
import dev.subalert.item.RecurringItemRepository
import dev.subalert.user.AppUser
import dev.subalert.user.AppUserPrincipal
import dev.subalert.user.AppUserRepository
import dev.subalert.web.NotFoundException
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.http.HttpStatus
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Service
class ReminderService(
    private val users: AppUserRepository,
    private val items: RecurringItemRepository,
    private val notifications: NotificationRepository,
    private val mailer: NotificationMailer,
    private val properties: AppProperties,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * Creates in-app reminders for payments due within each user's "danger" window and for subscriptions
     * expiring within the "warning" window. Idempotent: one reminder per item, type and due date.
     */
    @Transactional
    fun generateReminders(): Int = users.findAll().sumOf { generateFor(it) }

    private fun generateFor(user: AppUser): Int {
        val today = LocalDate.now(clock.withZone(user.zoneId()))
        val emailStatus = if (user.emailNotifications && !user.email.isNullOrBlank() && mailer.enabled) {
            EmailStatus.PENDING
        } else {
            EmailStatus.SKIPPED
        }
        var created = 0
        for (item in items.findAllByOwnerIdOrderByNameAsc(user.id!!)) {
            if (!item.active || !item.kind.isExpense) continue
            item.schedule().occurrencesBetween(today, today.plusDays(user.dangerDays.toLong())).forEach { due ->
                if (createIfAbsent(user, item, NotificationType.UPCOMING_PAYMENT, due, today, emailStatus)) created++
            }
            val expiration = item.expirationDate
            if (expiration != null && !expiration.isBefore(today) &&
                ChronoUnit.DAYS.between(today, expiration) <= user.warningDays
            ) {
                if (createIfAbsent(user, item, NotificationType.EXPIRING, expiration, today, emailStatus)) created++
            }
        }
        return created
    }

    private fun createIfAbsent(
        user: AppUser,
        item: RecurringItem,
        type: NotificationType,
        due: LocalDate,
        today: LocalDate,
        emailStatus: EmailStatus,
    ): Boolean {
        if (notifications.existsByItemIdAndTypeAndDueDate(item.id!!, type, due)) return false
        val days = ChronoUnit.DAYS.between(today, due)
        val whenText = when (days) {
            0L -> "today"
            1L -> "tomorrow"
            else -> "in $days days (${due.format(DateTimeFormatter.ISO_LOCAL_DATE)})"
        }
        val money = "${item.amount.setScale(2)} ${user.currency}"
        val (title, message) = when (type) {
            NotificationType.UPCOMING_PAYMENT ->
                "${item.name} renews $whenText" to "${item.name} will charge $money $whenText."
            NotificationType.EXPIRING ->
                "${item.name} expires $whenText" to "${item.name} expires $whenText. No further payments after that date."
        }
        notifications.save(
            Notification(
                ownerId = user.id!!,
                itemId = item.id!!,
                type = type,
                dueDate = due,
                title = title,
                message = message,
                amount = if (type == NotificationType.UPCOMING_PAYMENT) item.amount else null,
                emailStatus = emailStatus,
                createdAt = clock.instant(),
            ),
        )
        return true
    }

    /** Sends pending reminder e-mails, retrying failures on later runs up to the configured maximum. */
    @Transactional
    fun deliverPendingEmails(): Int {
        var sent = 0
        for (notification in notifications.findAllByEmailStatus(EmailStatus.PENDING)) {
            val user = users.findById(notification.ownerId).orElse(null)
            val email = user?.email
            if (user == null || email.isNullOrBlank() || !user.emailNotifications || !mailer.enabled) {
                notification.emailStatus = EmailStatus.SKIPPED
                continue
            }
            try {
                mailer.send(email, notification.title, notification.message)
                notification.emailStatus = EmailStatus.SENT
                sent++
            } catch (e: Exception) {
                notification.emailAttempts++
                log.warn("Reminder e-mail {} failed (attempt {}): {}", notification.id, notification.emailAttempts, e.message)
                if (notification.emailAttempts >= properties.reminders.maxEmailAttempts) {
                    notification.emailStatus = EmailStatus.FAILED
                }
            }
        }
        return sent
    }
}

@Component
class ReminderJob(private val reminderService: ReminderService) {
    private val log = LoggerFactory.getLogger(javaClass)

    @EventListener(ApplicationReadyEvent::class)
    fun onStartup() = execute()

    @Scheduled(cron = "\${app.reminders.cron}")
    fun execute() {
        try {
            val created = reminderService.generateReminders()
            val sent = reminderService.deliverPendingEmails()
            if (created > 0 || sent > 0) log.info("Reminder job created {} notifications, sent {} e-mails", created, sent)
        } catch (e: Exception) {
            log.error("Reminder job failed", e)
        }
    }
}

data class NotificationDto(
    val id: Long,
    val itemId: Long,
    val type: NotificationType,
    val dueDate: LocalDate,
    val title: String,
    val message: String,
    val amount: BigDecimal?,
    val read: Boolean,
    val createdAt: Instant,
    val emailStatus: EmailStatus,
) {
    companion object {
        fun from(n: Notification) = NotificationDto(
            n.id!!, n.itemId, n.type, n.dueDate, n.title, n.message, n.amount, n.readAt != null, n.createdAt, n.emailStatus,
        )
    }
}

data class NotificationList(val unreadCount: Long, val notifications: List<NotificationDto>)

@RestController
@RequestMapping("/api/notifications")
class NotificationController(
    private val notifications: NotificationRepository,
    private val clock: Clock,
) {
    @GetMapping
    @Transactional(readOnly = true)
    fun list(@AuthenticationPrincipal user: AppUserPrincipal) = NotificationList(
        notifications.countByOwnerIdAndReadAtIsNull(user.id),
        notifications.findTop100ByOwnerIdOrderByCreatedAtDescIdDesc(user.id).map(NotificationDto::from),
    )

    @PostMapping("/{id}/read")
    @Transactional
    fun markRead(@AuthenticationPrincipal user: AppUserPrincipal, @PathVariable id: Long): NotificationDto {
        val notification = notifications.findByIdAndOwnerId(id, user.id)
            ?: throw NotFoundException("Notification $id not found")
        if (notification.readAt == null) notification.readAt = clock.instant()
        return NotificationDto.from(notification)
    }

    @PostMapping("/read-all")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun markAllRead(@AuthenticationPrincipal user: AppUserPrincipal) {
        notifications.markAllRead(user.id, clock.instant())
    }
}
