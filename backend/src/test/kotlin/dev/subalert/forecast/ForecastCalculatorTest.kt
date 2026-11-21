package dev.subalert.forecast

import dev.subalert.category.Category
import dev.subalert.item.BillingCycle
import dev.subalert.item.ItemKind
import dev.subalert.item.RecurringItem
import dev.subalert.item.Urgency
import dev.subalert.user.AlertThresholds
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals

class ForecastCalculatorTest {

    private val thresholds = AlertThresholds(14, 7, 3)
    private val today = LocalDate.parse("2026-11-21")
    private var nextId = 1L

    private val housing = Category(1, "Housing", "#7c3aed", id = 10)
    private val streaming = Category(1, "Streaming", "#db2777", id = 11)

    private fun item(
        kind: ItemKind,
        amount: String,
        start: String,
        cycle: BillingCycle = BillingCycle.MONTHLY,
        category: Category? = null,
        expiration: String? = null,
        active: Boolean = true,
        name: String = "item-$nextId",
    ) = RecurringItem(
        ownerId = 1, kind = kind, name = name, amount = BigDecimal(amount), billingCycle = cycle,
        startDate = LocalDate.parse(start), expirationDate = expiration?.let(LocalDate::parse),
        category = category, active = active, id = nextId++,
    )

    /** The worked example from the README: 2000 income, 900 bills, 50 monthly subs, 120 yearly subdue. */
    private fun readmeExample() = listOf(
        item(ItemKind.INCOME, "2000.00", "2026-01-01", name = "Salary"),
        item(ItemKind.BILL, "750.00", "2026-01-01", category = housing, name = "Rent"),
        item(ItemKind.BILL, "100.00", "2026-01-05", name = "Electricity"),
        item(ItemKind.BILL, "50.00", "2026-01-10", name = "Internet"),
        item(ItemKind.SUBSCRIPTION, "50.00", "2026-01-23", category = streaming, name = "Streaming bundle"),
        item(ItemKind.SUBSCRIPTION, "120.00", "2025-11-28", BillingCycle.YEARLY, streaming, name = "Cloud storage"),
    )

    @Test
    fun `cash flow counts yearly payment in its month while budget spreads it`() {
        val forecast = ForecastCalculator.month(readmeExample(), YearMonth.of(2026, 11), today, thresholds)

        assertEquals(BigDecimal("2000.00"), forecast.cashFlow.income)
        assertEquals(BigDecimal("900.00"), forecast.cashFlow.bills)
        assertEquals(BigDecimal("170.00"), forecast.cashFlow.subscriptions)
        assertEquals(BigDecimal("930.00"), forecast.cashFlow.left)

        assertEquals(BigDecimal("60.00"), forecast.budget.subscriptions)
        assertEquals(BigDecimal("1040.00"), forecast.budget.left)
    }

    @Test
    fun `outside the yearly payment month cash flow is higher than the budget`() {
        val forecast = ForecastCalculator.month(readmeExample(), YearMonth.of(2026, 12), today, thresholds)
        assertEquals(BigDecimal("1050.00"), forecast.cashFlow.left)
        assertEquals(BigDecimal("1040.00"), forecast.budget.left)
    }

    @Test
    fun `payments are listed chronologically with urgency for expenses only`() {
        val forecast = ForecastCalculator.month(readmeExample(), YearMonth.of(2026, 11), today, thresholds)
        assertEquals(
            listOf("Rent", "Salary", "Electricity", "Internet", "Streaming bundle", "Cloud storage"),
            forecast.payments.map { it.name },
        )
        val cloud = forecast.payments.single { it.name == "Cloud storage" }
        assertEquals(7, cloud.daysUntil)
        assertEquals(Urgency.HIGH, cloud.urgency)
        assertEquals(Urgency.CRITICAL, forecast.payments.single { it.name == "Streaming bundle" }.urgency)
        assertEquals(Urgency.NONE, forecast.payments.single { it.name == "Salary" }.urgency)
        assertEquals(Urgency.NONE, forecast.payments.single { it.name == "Rent" }.urgency, "past payment")
    }

    @Test
    fun `category breakdown groups expenses and keeps uncategorised items`() {
        val forecast = ForecastCalculator.month(readmeExample(), YearMonth.of(2026, 11), today, thresholds)
        val byName = forecast.categories.associateBy { it.category?.name }
        assertEquals(BigDecimal("750.00"), byName["Housing"]!!.dueThisMonth)
        assertEquals(BigDecimal("170.00"), byName["Streaming"]!!.dueThisMonth)
        assertEquals(BigDecimal("60.00"), byName["Streaming"]!!.monthlyEquivalent)
        assertEquals(BigDecimal("150.00"), byName[null]!!.monthlyEquivalent)
        assertEquals("Housing", forecast.categories.first().category?.name)
    }

    @Test
    fun `inactive and expired items are excluded from both views`() {
        val items = listOf(
            item(ItemKind.INCOME, "1000", "2026-01-01"),
            item(ItemKind.SUBSCRIPTION, "15", "2026-01-03", active = false),
            item(ItemKind.SUBSCRIPTION, "20", "2026-01-03", expiration = "2026-11-01"),
        )
        val forecast = ForecastCalculator.month(items, YearMonth.of(2026, 11), today, thresholds)
        assertEquals(BigDecimal("1000.00"), forecast.cashFlow.left)
        assertEquals(BigDecimal("1000.00"), forecast.budget.left)
    }

    @Test
    fun `upcoming payments summarise the alert window and expiring subscriptions`() {
        val items = readmeExample() + item(
            ItemKind.SUBSCRIPTION, "9.99", "2026-01-30", expiration = "2026-11-30", name = "Music",
        )
        val upcoming = ForecastCalculator.upcoming(items, today, 30, thresholds)

        assertEquals(listOf("Streaming bundle", "Cloud storage", "Rent"), upcoming.payments.take(3).map { it.name })
        assertEquals(2, upcoming.alert.count)
        assertEquals(BigDecimal("170.00"), upcoming.alert.total)
        assertEquals(7, upcoming.alert.withinDays)
        assertEquals(listOf("Music"), upcoming.expiring.map { it.name })
        assertEquals(9, upcoming.expiring.single().daysUntil)
        assertEquals(false, upcoming.payments.any { it.kind == ItemKind.INCOME })
    }
}
