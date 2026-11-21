package dev.subalert.api

import dev.subalert.IntegrationTest
import dev.subalert.notification.EmailStatus
import dev.subalert.notification.NotificationRepository
import dev.subalert.notification.ReminderService
import dev.subalert.user.AppUser
import dev.subalert.user.AppUserRepository
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ForecastAndReminderApiTest : IntegrationTest() {

    @Autowired
    lateinit var reminderService: ReminderService

    @Autowired
    lateinit var notifications: NotificationRepository

    @Autowired
    lateinit var users: AppUserRepository

    @AfterTest
    fun resetMailer() {
        mailer.sent.clear()
        mailer.failNext = 0
        mailer.enabled = true
    }

    private fun create(user: AppUser, kind: String, name: String, amount: String, start: String, cycle: String = "MONTHLY", expiration: String? = null) {
        mockMvc.post("/api/items") {
            asUser(user)
            jsonBody(
                mapOf(
                    "kind" to kind, "name" to name, "amount" to amount, "billingCycle" to cycle,
                    "startDate" to start, "expirationDate" to expiration,
                ),
            )
        }.andExpect { status { isCreated() } }
    }

    private fun seed(user: AppUser) {
        create(user, "INCOME", "Salary", "2000", "2026-01-01")
        create(user, "BILL", "Rent", "750", "2026-01-01")
        create(user, "BILL", "Electricity", "100", "2026-01-05")
        create(user, "BILL", "Internet", "50", "2026-01-10")
        create(user, "SUBSCRIPTION", "Streaming", "50", "2026-01-23")
        create(user, "SUBSCRIPTION", "Cloud storage", "120", "2025-11-28", "YEARLY")
        create(user, "SUBSCRIPTION", "Music", "9.99", "2026-01-30", expiration = "2026-11-30")
    }

    @Test
    fun `forecast returns cash flow and budget for the requested month`() {
        val user = newUser()
        seed(user)

        mockMvc.get("/api/forecast?month=2026-11") { asUser(user) }.andExpect {
            status { isOk() }
            jsonPath("$.month") { value("2026-11") }
            jsonPath("$.cashFlow.income") { value(2000.0) }
            jsonPath("$.cashFlow.expenses") { value(1070.0) }
            jsonPath("$.cashFlow.left") { value(930.0) }
            jsonPath("$.budget.left") { value(1030.01) }
            jsonPath("$.payments.length()") { value(6) }
        }

        mockMvc.get("/api/forecast") { asUser(user) }.andExpect { jsonPath("$.month") { value("2026-11") } }
        mockMvc.get("/api/forecast?month=2026-12") { asUser(user) }.andExpect {
            jsonPath("$.cashFlow.left") { value(1050.0) }
            jsonPath("$.budget.left") { value(1040.0) }
        }
    }

    @Test
    fun `upcoming endpoint powers the alert banner`() {
        val user = newUser()
        seed(user)

        mockMvc.get("/api/upcoming?days=14") { asUser(user) }.andExpect {
            status { isOk() }
            jsonPath("$.today") { value("2026-11-21") }
            jsonPath("$.alert.count") { value(2) }
            jsonPath("$.alert.total") { value(170.0) }
            jsonPath("$.payments[0].name") { value("Streaming") }
            jsonPath("$.payments[0].urgency") { value("CRITICAL") }
            jsonPath("$.expiring[0].name") { value("Music") }
        }
        mockMvc.get("/api/upcoming?days=1000") { asUser(user) }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `reminders are created once, listed and marked read`() {
        val user = newUser()
        seed(user)

        reminderService.generateReminders()
        reminderService.generateReminders()

        val mine = notifications.findTop100ByOwnerIdOrderByCreatedAtDescIdDesc(user.id!!)
        assertEquals(
            setOf("Streaming renews in 2 days (2026-11-23)", "Cloud storage renews in 7 days (2026-11-28)", "Music expires in 9 days (2026-11-30)"),
            mine.map { it.title }.toSet(),
        )

        mockMvc.get("/api/notifications") { asUser(user) }.andExpect {
            status { isOk() }
            jsonPath("$.unreadCount") { value(3) }
            jsonPath("$.notifications.length()") { value(3) }
        }

        mockMvc.post("/api/notifications/${mine.first().id}/read") { asUser(user) }.andExpect {
            status { isOk() }
            jsonPath("$.read") { value(true) }
        }
        mockMvc.get("/api/notifications") { asUser(user) }.andExpect { jsonPath("$.unreadCount") { value(2) } }

        mockMvc.post("/api/notifications/read-all") { asUser(user) }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/notifications") { asUser(user) }.andExpect { jsonPath("$.unreadCount") { value(0) } }

        val intruder = newUser()
        mockMvc.post("/api/notifications/${mine.first().id}/read") { asUser(intruder) }.andExpect { status { isNotFound() } }
    }

    @Test
    fun `reminder emails are sent when enabled and retried after failures`() {
        val user = newUser()
        user.email = "me@example.com"
        user.emailNotifications = true
        users.save(user)
        create(user, "SUBSCRIPTION", "Gym", "29.90", "2026-01-22")

        mailer.failNext = 1
        reminderService.generateReminders()
        assertEquals(0, reminderService.deliverPendingEmails())
        val pending = notifications.findTop100ByOwnerIdOrderByCreatedAtDescIdDesc(user.id!!).single()
        assertEquals(EmailStatus.PENDING, pending.emailStatus)
        assertEquals(1, pending.emailAttempts)

        assertEquals(1, reminderService.deliverPendingEmails())
        assertEquals("me@example.com", mailer.sent.single().to)
        assertEquals("Gym renews tomorrow", mailer.sent.single().subject)
        assertEquals(
            EmailStatus.SENT,
            notifications.findTop100ByOwnerIdOrderByCreatedAtDescIdDesc(user.id!!).single().emailStatus,
        )
    }
}
