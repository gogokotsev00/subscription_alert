package dev.subalert.item

import dev.subalert.category.Category
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.Version
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** A recurring money flow: income, a regular bill (rent, electricity, internet) or a subscription. */
@Entity
@Table(name = "recurring_item")
class RecurringItem(
    @Column(name = "owner_id", nullable = false, updatable = false)
    var ownerId: Long,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var kind: ItemKind,

    @Column(nullable = false)
    var name: String,

    @Column(nullable = false, precision = 12, scale = 2)
    var amount: BigDecimal,

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_cycle", nullable = false)
    var billingCycle: BillingCycle,

    @Column(name = "start_date", nullable = false)
    var startDate: LocalDate,

    @Column(name = "expiration_date")
    var expirationDate: LocalDate? = null,

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    var category: Category? = null,

    @Column(nullable = false)
    var active: Boolean = true,

    var notes: String? = null,

    var url: String? = null,

    @Version
    var version: Long = 0,

    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
) {
    fun schedule() = PaymentSchedule(startDate, billingCycle, expirationDate, active)

    @PreUpdate
    fun touch() {
        updatedAt = Instant.now()
    }
}

interface RecurringItemRepository : JpaRepository<RecurringItem, Long> {
    @EntityGraph(attributePaths = ["category"])
    fun findAllByOwnerIdOrderByNameAsc(ownerId: Long): List<RecurringItem>

    @EntityGraph(attributePaths = ["category"])
    fun findAllByOwnerIdAndKindOrderByNameAsc(ownerId: Long, kind: ItemKind): List<RecurringItem>

    @EntityGraph(attributePaths = ["category"])
    fun findByIdAndOwnerId(id: Long, ownerId: Long): RecurringItem?
}
