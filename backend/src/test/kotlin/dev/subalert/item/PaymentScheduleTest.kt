package dev.subalert.item

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaymentScheduleTest {

    private fun date(s: String) = LocalDate.parse(s)

    @Test
    fun `monthly payments repeat on the same day of month`() {
        val schedule = PaymentSchedule(date("2026-01-15"), BillingCycle.MONTHLY)
        assertEquals(
            listOf(date("2026-03-15"), date("2026-04-15"), date("2026-05-15")),
            schedule.occurrencesBetween(date("2026-03-01"), date("2026-05-31")),
        )
    }

    @Test
    fun `payment on the 31st falls on the last day of short months without drifting`() {
        val schedule = PaymentSchedule(date("2026-01-31"), BillingCycle.MONTHLY)
        assertEquals(
            listOf(date("2026-01-31"), date("2026-02-28"), date("2026-03-31"), date("2026-04-30"), date("2026-05-31")),
            schedule.occurrencesBetween(date("2026-01-01"), date("2026-05-31")),
        )
    }

    @Test
    fun `yearly payment on 29 February is charged on 28 February in non-leap years`() {
        val schedule = PaymentSchedule(date("2028-02-29"), BillingCycle.YEARLY)
        assertEquals(
            listOf(date("2028-02-29"), date("2029-02-28"), date("2030-02-28"), date("2031-02-28"), date("2032-02-29")),
            schedule.occurrencesBetween(date("2028-01-01"), date("2032-12-31")),
        )
    }

    @Test
    fun `yearly payments only occur in their month`() {
        val schedule = PaymentSchedule(date("2025-12-10"), BillingCycle.YEARLY)
        assertEquals(emptyList(), schedule.occurrencesBetween(date("2026-11-01"), date("2026-11-30")))
        assertEquals(listOf(date("2026-12-10")), schedule.occurrencesBetween(date("2026-12-01"), date("2026-12-31")))
    }

    @Test
    fun `expiration date is exclusive - no renewal on or after it`() {
        val schedule = PaymentSchedule(date("2026-01-10"), BillingCycle.MONTHLY, expirationDate = date("2026-04-10"))
        assertEquals(
            listOf(date("2026-01-10"), date("2026-02-10"), date("2026-03-10")),
            schedule.occurrencesBetween(date("2026-01-01"), date("2026-12-31")),
        )
        assertNull(schedule.nextOccurrence(date("2026-03-11")))
    }

    @Test
    fun `nothing is scheduled before the start date or for inactive items`() {
        val schedule = PaymentSchedule(date("2026-06-01"), BillingCycle.MONTHLY)
        assertEquals(emptyList(), schedule.occurrencesBetween(date("2026-01-01"), date("2026-05-31")))
        assertEquals(
            emptyList(),
            schedule.copy(active = false).occurrencesBetween(date("2026-01-01"), date("2026-12-31")),
        )
    }

    @Test
    fun `next occurrence includes today and handles future start dates`() {
        val monthly = PaymentSchedule(date("2026-01-21"), BillingCycle.MONTHLY)
        assertEquals(date("2026-11-21"), monthly.nextOccurrence(date("2026-11-21")))
        assertEquals(date("2026-12-21"), monthly.nextOccurrence(date("2026-11-22")))

        val yearlyInFuture = PaymentSchedule(date("2028-03-01"), BillingCycle.YEARLY)
        assertEquals(date("2028-03-01"), yearlyInFuture.nextOccurrence(date("2026-11-21")))
    }

    @Test
    fun `in effect check respects start and exclusive expiration`() {
        val schedule = PaymentSchedule(date("2026-03-15"), BillingCycle.YEARLY, expirationDate = date("2027-03-01"))
        assertTrue(schedule.isInEffectDuring(date("2026-03-01"), date("2026-03-31")))
        assertTrue(!schedule.isInEffectDuring(date("2026-02-01"), date("2026-02-28")))
        assertTrue(!schedule.isInEffectDuring(date("2027-03-01"), date("2027-03-31")))
    }

    @Test
    fun `monthly equivalent spreads yearly amounts over twelve months`() {
        assertEquals(BigDecimal("10.00"), PaymentSchedule.monthlyEquivalent(BigDecimal("120"), BillingCycle.YEARLY))
        assertEquals(BigDecimal("8.33"), PaymentSchedule.monthlyEquivalent(BigDecimal("99.99"), BillingCycle.YEARLY))
        assertEquals(BigDecimal("12.99"), PaymentSchedule.monthlyEquivalent(BigDecimal("12.99"), BillingCycle.MONTHLY))
    }
}
