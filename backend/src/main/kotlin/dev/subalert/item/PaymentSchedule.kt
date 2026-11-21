package dev.subalert.item

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ItemKind {
    INCOME, BILL, SUBSCRIPTION;

    val isExpense get() = this != INCOME
}

enum class BillingCycle(val months: Long) { MONTHLY(1), YEARLY(12) }

/**
 * Pure payment-schedule rules shared by forecasts, alerts and reminders.
 *
 * - Occurrence `n` is always computed from the original [startDate] (`startDate + n cycles`), so a payment on
 *   the 31st falls on the last day of shorter months but returns to the 31st afterwards (no drift).
 * - A yearly payment on 29 February is charged on 28 February in non-leap years.
 * - [expirationDate] is exclusive: the subscription ends that day and no renewal is charged on or after it.
 */
data class PaymentSchedule(
    val startDate: LocalDate,
    val cycle: BillingCycle,
    val expirationDate: LocalDate? = null,
    val active: Boolean = true,
) {
    fun occurrence(n: Long): LocalDate = when (cycle) {
        BillingCycle.MONTHLY -> startDate.plusMonths(n)
        BillingCycle.YEARLY -> startDate.plusYears(n)
    }

    /** All payment dates within the inclusive range [from]..[to]. */
    fun occurrencesBetween(from: LocalDate, to: LocalDate): List<LocalDate> {
        if (!active || to.isBefore(from) || to.isBefore(startDate)) return emptyList()
        val elapsedCycles = ChronoUnit.MONTHS.between(startDate, from) / cycle.months
        var n = maxOf(0L, elapsedCycles - 1)
        val result = mutableListOf<LocalDate>()
        while (true) {
            val date = occurrence(n++)
            if (date.isAfter(to) || isExpiredOn(date)) break
            if (!date.isBefore(from)) result += date
        }
        return result
    }

    /** First payment date on or after [date], or `null` if the schedule ends before that. */
    fun nextOccurrence(date: LocalDate): LocalDate? {
        val from = maxOf(date, startDate)
        return occurrencesBetween(from, from.plusMonths(cycle.months)).firstOrNull()
    }

    fun isExpiredOn(date: LocalDate) = expirationDate != null && !date.isBefore(expirationDate)

    /** True if the schedule is running at any point within the inclusive range. */
    fun isInEffectDuring(from: LocalDate, to: LocalDate) =
        active && !startDate.isAfter(to) && (expirationDate == null || expirationDate.isAfter(from))

    companion object {
        /** Amount to set aside per month: yearly amounts are spread over 12 months. */
        fun monthlyEquivalent(amount: BigDecimal, cycle: BillingCycle): BigDecimal = when (cycle) {
            BillingCycle.MONTHLY -> amount.setScale(2, RoundingMode.HALF_UP)
            BillingCycle.YEARLY -> amount.divide(BigDecimal(12), 2, RoundingMode.HALF_UP)
        }
    }
}
