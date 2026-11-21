package dev.subalert.notification

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

enum class NotificationType { UPCOMING_PAYMENT, EXPIRING }

enum class EmailStatus { PENDING, SENT, FAILED, SKIPPED }

@Entity
@Table(name = "notification")
class Notification(
    @Column(name = "owner_id", nullable = false, updatable = false)
    var ownerId: Long,

    @Column(name = "item_id", nullable = false, updatable = false)
    var itemId: Long,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var type: NotificationType,

    @Column(name = "due_date", nullable = false)
    var dueDate: LocalDate,

    @Column(nullable = false)
    var title: String,

    @Column(nullable = false)
    var message: String,

    @Column(precision = 12, scale = 2)
    var amount: BigDecimal? = null,

    @Column(name = "read_at")
    var readAt: Instant? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "email_status", nullable = false)
    var emailStatus: EmailStatus = EmailStatus.SKIPPED,

    @Column(name = "email_attempts", nullable = false)
    var emailAttempts: Int = 0,

    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now(),

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
)

interface NotificationRepository : JpaRepository<Notification, Long> {
    fun findTop100ByOwnerIdOrderByCreatedAtDescIdDesc(ownerId: Long): List<Notification>
    fun findByIdAndOwnerId(id: Long, ownerId: Long): Notification?
    fun countByOwnerIdAndReadAtIsNull(ownerId: Long): Long
    fun existsByItemIdAndTypeAndDueDate(itemId: Long, type: NotificationType, dueDate: LocalDate): Boolean
    fun findAllByEmailStatus(status: EmailStatus): List<Notification>

    @Modifying
    @Query("update Notification n set n.readAt = :now where n.ownerId = :ownerId and n.readAt is null")
    fun markAllRead(ownerId: Long, now: Instant): Int
}
