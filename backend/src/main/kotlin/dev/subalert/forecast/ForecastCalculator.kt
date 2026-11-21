package dev.subalert.forecast

import dev.subalert.category.CategoryDto
import dev.subalert.item.ItemKind
import dev.subalert.item.PaymentSchedule
import dev.subalert.item.RecurringItem
import dev.subalert.item.Urgency
import dev.subalert.user.AlertThresholds
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class Totals(
    val income: BigDecimal,
    val bills: BigDecimal,
    val subscriptions: BigDecimal,
) {
    val expenses: BigDecimal get() = bills + subscriptions
    val left: BigDecimal get() = income - expenses
}

data class PaymentOccurrence(
    val itemId: Long,
    val name: String,
    val kind: ItemKind,
    val date: LocalDate,
    val amount: BigDecimal,
    val category: CategoryDto?,
    val daysUntil: Long,
    val urgency: Urgency,
)

data class CategoryBreakdown(
    val category: CategoryDto?,
    val dueThisMonth: BigDecimal,
    val monthlyEquivalent: BigDecimal,
)

data class MonthForecast(
    val month: YearMonth,
    /** Money actually scheduled to move in this month (yearly payments count in full in their month). */
    val cashFlow: Totals,
    /** Monthly budget: yearly amounts are spread evenly (amount / 12) over every month. */
    val budget: Totals,
    val categories: List<CategoryBreakdown>,
    val payments: List<PaymentOccurrence>,
)

data class ExpiringItem(val itemId: Long, val name: String, val expirationDate: LocalDate, val daysUntil: Long)

data class AlertSummary(val count: Int, val total: BigDecimal, val withinDays: Int)

data class UpcomingPayments(
    val today: LocalDate,
    val horizonDays: Int,
    val alert: AlertSummary,
    val payments: List<PaymentOccurrence>,
    val expiring: List<ExpiringItem>,
)

/** Pure calculations behind the dashboard, calendar and alerts. */
object ForecastCalculator {

    fun month(items: List<RecurringItem>, month: YearMonth, today: LocalDate, thresholds: AlertThresholds): MonthForecast {
        val first = month.atDay(1)
        val last = month.atEndOfMonth()
        val payments = occurrences(items, first, last, today, thresholds)
        val inEffect = items.filter { it.schedule().isInEffectDuring(first, last) }

        val cashFlow = totals(payments.map { it.kind to it.amount })
        val budget = totals(inEffect.map { it.kind to monthly(it) })

        val categories = items.filter { it.kind.isExpense }
            .groupBy { it.category?.id }
            .map { (_, group) ->
                val ids = group.map { it.id }.toSet()
                CategoryBreakdown(
                    category = group.first().category?.let(CategoryDto::from),
                    dueThisMonth = payments.filter { it.itemId in ids }.sumOf { it.amount },
                    monthlyEquivalent = group.filter { it in inEffect }.sumOf { monthly(it) },
                )
            }
            .filter { it.dueThisMonth.signum() != 0 || it.monthlyEquivalent.signum() != 0 }
            .sortedByDescending { it.monthlyEquivalent.max(it.dueThisMonth) }

        return MonthForecast(month, cashFlow, budget, categories, payments)
    }

    fun upcoming(items: List<RecurringItem>, today: LocalDate, horizonDays: Int, thresholds: AlertThresholds): UpcomingPayments {
        val end = today.plusDays(horizonDays.toLong())
        val payments = occurrences(items.filter { it.kind.isExpense }, today, end, today, thresholds)
        val alerting = payments.filter { it.urgency == Urgency.HIGH || it.urgency == Urgency.CRITICAL }
        val expiring = items
            .filter { it.active && it.expirationDate != null && !it.expirationDate!!.isBefore(today) && !it.expirationDate!!.isAfter(end) }
            .map { ExpiringItem(it.id!!, it.name, it.expirationDate!!, ChronoUnit.DAYS.between(today, it.expirationDate)) }
            .sortedBy { it.expirationDate }
        return UpcomingPayments(
            today = today,
            horizonDays = horizonDays,
            alert = AlertSummary(alerting.size, alerting.sumOf { it.amount }, thresholds.dangerDays),
            payments = payments,
            expiring = expiring,
        )
    }

    private fun occurrences(
        items: List<RecurringItem>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        thresholds: AlertThresholds,
    ) = items.flatMap { item ->
        item.schedule().occurrencesBetween(from, to).map { date ->
            val daysUntil = ChronoUnit.DAYS.between(today, date)
            PaymentOccurrence(
                itemId = item.id!!,
                name = item.name,
                kind = item.kind,
                date = date,
                amount = item.amount,
                category = item.category?.let(CategoryDto::from),
                daysUntil = daysUntil,
                urgency = if (item.kind.isExpense) Urgency.of(daysUntil, thresholds) else Urgency.NONE,
            )
        }
    }.sortedWith(compareBy({ it.date }, { it.name }))

    private fun monthly(item: RecurringItem) = PaymentSchedule.monthlyEquivalent(item.amount, item.billingCycle)

    private fun totals(entries: List<Pair<ItemKind, BigDecimal>>): Totals {
        fun sum(kind: ItemKind) = entries.filter { it.first == kind }.sumOf { it.second }.setScale(2)
        return Totals(sum(ItemKind.INCOME), sum(ItemKind.BILL), sum(ItemKind.SUBSCRIPTION))
    }
}
