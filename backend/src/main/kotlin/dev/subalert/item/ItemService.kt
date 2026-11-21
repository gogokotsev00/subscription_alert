package dev.subalert.item

import com.fasterxml.jackson.annotation.JsonIgnore
import dev.subalert.category.CategoryDto
import dev.subalert.category.CategoryService
import dev.subalert.user.AlertThresholds
import dev.subalert.user.AppUserPrincipal
import dev.subalert.user.UserService
import dev.subalert.web.NotFoundException
import jakarta.validation.Valid
import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class ItemRequest(
    val kind: ItemKind,
    @field:NotBlank @field:Size(max = 150) val name: String,
    @field:DecimalMin("0.00") @field:DecimalMax("9999999999.99") @field:Digits(integer = 10, fraction = 2)
    val amount: BigDecimal,
    val billingCycle: BillingCycle,
    val startDate: LocalDate,
    val expirationDate: LocalDate? = null,
    val categoryId: Long? = null,
    val active: Boolean = true,
    @field:Size(max = 2000) val notes: String? = null,
    @field:Size(max = 500) @field:Pattern(regexp = "^(https?://.*)?$", message = "must start with http:// or https://")
    val url: String? = null,
) {
    @JsonIgnore
    @AssertTrue(message = "expiration date must be after the start/renewal date")
    fun isExpirationAfterStart() = expirationDate == null || expirationDate.isAfter(startDate)
}

data class ItemDto(
    val id: Long,
    val kind: ItemKind,
    val name: String,
    val amount: BigDecimal,
    val billingCycle: BillingCycle,
    val startDate: LocalDate,
    val expirationDate: LocalDate?,
    val category: CategoryDto?,
    val active: Boolean,
    val notes: String?,
    val url: String?,
    val monthlyEquivalent: BigDecimal,
    val nextPaymentDate: LocalDate?,
    val daysUntilNextPayment: Long?,
    val urgency: Urgency,
    val expiresSoon: Boolean,
) {
    companion object {
        fun from(item: RecurringItem, today: LocalDate, thresholds: AlertThresholds): ItemDto {
            val schedule = item.schedule()
            val next = schedule.nextOccurrence(today)
            val daysUntil = next?.let { ChronoUnit.DAYS.between(today, it) }
            val urgency = if (item.kind.isExpense && daysUntil != null) Urgency.of(daysUntil, thresholds) else Urgency.NONE
            val expiresSoon = item.active && item.expirationDate != null &&
                !item.expirationDate!!.isBefore(today) &&
                ChronoUnit.DAYS.between(today, item.expirationDate) <= thresholds.warningDays
            return ItemDto(
                id = item.id!!,
                kind = item.kind,
                name = item.name,
                amount = item.amount,
                billingCycle = item.billingCycle,
                startDate = item.startDate,
                expirationDate = item.expirationDate,
                category = item.category?.let(CategoryDto::from),
                active = item.active,
                notes = item.notes,
                url = item.url,
                monthlyEquivalent = PaymentSchedule.monthlyEquivalent(item.amount, item.billingCycle),
                nextPaymentDate = next,
                daysUntilNextPayment = daysUntil,
                urgency = urgency,
                expiresSoon = expiresSoon,
            )
        }
    }
}

@Service
class ItemService(
    private val items: RecurringItemRepository,
    private val categories: CategoryService,
    private val users: UserService,
    private val clock: Clock,
) {
    @Transactional(readOnly = true)
    fun list(ownerId: Long, kind: ItemKind?): List<ItemDto> {
        val user = users.get(ownerId)
        val today = LocalDate.now(clock.withZone(user.zoneId()))
        val found = if (kind == null) items.findAllByOwnerIdOrderByNameAsc(ownerId)
        else items.findAllByOwnerIdAndKindOrderByNameAsc(ownerId, kind)
        return found.map { ItemDto.from(it, today, user.alertThresholds()) }
    }

    @Transactional(readOnly = true)
    fun get(ownerId: Long, id: Long): ItemDto = toDto(ownerId, require(ownerId, id))

    @Transactional
    fun create(ownerId: Long, request: ItemRequest): ItemDto {
        val item = RecurringItem(
            ownerId = ownerId,
            kind = request.kind,
            name = request.name,
            amount = request.amount,
            billingCycle = request.billingCycle,
            startDate = request.startDate,
        )
        apply(ownerId, item, request)
        return toDto(ownerId, items.save(item))
    }

    @Transactional
    fun update(ownerId: Long, id: Long, request: ItemRequest): ItemDto {
        val item = require(ownerId, id)
        apply(ownerId, item, request)
        return toDto(ownerId, items.saveAndFlush(item))
    }

    @Transactional
    fun delete(ownerId: Long, id: Long) = items.delete(require(ownerId, id))

    private fun require(ownerId: Long, id: Long) =
        items.findByIdAndOwnerId(id, ownerId) ?: throw NotFoundException("Item $id not found")

    private fun apply(ownerId: Long, item: RecurringItem, request: ItemRequest) {
        item.kind = request.kind
        item.name = request.name.trim()
        item.amount = request.amount
        item.billingCycle = request.billingCycle
        item.startDate = request.startDate
        item.expirationDate = request.expirationDate
        item.category = request.categoryId?.let { categories.require(ownerId, it) }
        item.active = request.active
        item.notes = request.notes?.trim()?.takeIf { it.isNotEmpty() }
        item.url = request.url?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun toDto(ownerId: Long, item: RecurringItem): ItemDto {
        val user = users.get(ownerId)
        return ItemDto.from(item, LocalDate.now(clock.withZone(user.zoneId())), user.alertThresholds())
    }
}

@RestController
@RequestMapping("/api/items")
class ItemController(private val service: ItemService) {

    @GetMapping
    fun list(@AuthenticationPrincipal user: AppUserPrincipal, @RequestParam(required = false) kind: ItemKind?) =
        service.list(user.id, kind)

    @GetMapping("/{id}")
    fun get(@AuthenticationPrincipal user: AppUserPrincipal, @PathVariable id: Long) = service.get(user.id, id)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@AuthenticationPrincipal user: AppUserPrincipal, @Valid @RequestBody request: ItemRequest) =
        service.create(user.id, request)

    @PutMapping("/{id}")
    fun update(
        @AuthenticationPrincipal user: AppUserPrincipal,
        @PathVariable id: Long,
        @Valid @RequestBody request: ItemRequest,
    ) = service.update(user.id, id, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@AuthenticationPrincipal user: AppUserPrincipal, @PathVariable id: Long) = service.delete(user.id, id)
}
