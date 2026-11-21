package dev.subalert.api

import dev.subalert.IntegrationTest
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemApiTest : IntegrationTest() {

    private fun subscription(vararg overrides: Pair<String, Any?>) = mapOf(
        "kind" to "SUBSCRIPTION",
        "name" to "Netflix",
        "amount" to "12.99",
        "billingCycle" to "MONTHLY",
        "startDate" to "2026-01-24",
    ) + overrides

    private fun createItem(user: dev.subalert.user.AppUser, body: Map<String, Any?>): Long {
        val result = mockMvc.post("/api/items") {
            asUser(user)
            jsonBody(body)
        }.andExpect { status { isCreated() } }.andReturn()
        return json.readTree(result.response.contentAsString)["id"].asLong()
    }

    @Test
    fun `creates a subscription and computes next payment and urgency`() {
        val user = newUser()
        mockMvc.post("/api/items") {
            asUser(user)
            jsonBody(subscription())
        }.andExpect {
            status { isCreated() }
            jsonPath("$.name") { value("Netflix") }
            jsonPath("$.amount") { value(12.99) }
            jsonPath("$.nextPaymentDate") { value("2026-11-24") }
            jsonPath("$.daysUntilNextPayment") { value(3) }
            jsonPath("$.urgency") { value("CRITICAL") }
            jsonPath("$.monthlyEquivalent") { value(12.99) }
            jsonPath("$.expiresSoon") { value(false) }
        }
    }

    @Test
    fun `yearly subscription far away is not urgent and lists by kind`() {
        val user = newUser()
        createItem(user, subscription("name" to "Domain", "amount" to "120", "billingCycle" to "YEARLY", "startDate" to "2026-03-01"))
        createItem(user, mapOf("kind" to "BILL", "name" to "Rent", "amount" to "800", "billingCycle" to "MONTHLY", "startDate" to "2026-01-01"))

        mockMvc.get("/api/items?kind=SUBSCRIPTION") { asUser(user) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(1) }
            jsonPath("$[0].name") { value("Domain") }
            jsonPath("$[0].nextPaymentDate") { value("2027-03-01") }
            jsonPath("$[0].urgency") { value("NONE") }
            jsonPath("$[0].monthlyEquivalent") { value(10.0) }
        }
        mockMvc.get("/api/items") { asUser(user) }.andExpect { jsonPath("$.length()") { value(2) } }
    }

    @Test
    fun `updates and deletes an item`() {
        val user = newUser()
        val id = createItem(user, subscription())
        val category = userService.let {
            val result = mockMvc.get("/api/categories") { asUser(user) }.andReturn()
            json.readTree(result.response.contentAsString).first { it["name"].asString() == "Streaming" }["id"].asLong()
        }

        mockMvc.put("/api/items/$id") {
            asUser(user)
            jsonBody(subscription("amount" to "15.49", "categoryId" to category, "expirationDate" to "2026-12-01"))
        }.andExpect {
            status { isOk() }
            jsonPath("$.amount") { value(15.49) }
            jsonPath("$.category.name") { value("Streaming") }
            jsonPath("$.expiresSoon") { value(true) }
        }

        mockMvc.delete("/api/items/$id") { asUser(user) }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/items/$id") { asUser(user) }.andExpect { status { isNotFound() } }
    }

    @Test
    fun `rejects invalid input with field errors`() {
        val user = newUser()
        mockMvc.post("/api/items") {
            asUser(user)
            jsonBody(subscription("name" to " ", "amount" to "-1", "expirationDate" to "2026-01-01", "url" to "javascript:alert(1)"))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.errors.name") { exists() }
            jsonPath("$.errors.amount") { exists() }
            jsonPath("$.errors.expirationAfterStart") { exists() }
            jsonPath("$.errors.url") { exists() }
        }
    }

    @Test
    fun `users cannot see or modify each others items`() {
        val owner = newUser()
        val intruder = newUser()
        val id = createItem(owner, subscription())

        mockMvc.get("/api/items/$id") { asUser(intruder) }.andExpect { status { isNotFound() } }
        mockMvc.put("/api/items/$id") { asUser(intruder); jsonBody(subscription()) }.andExpect { status { isNotFound() } }
        mockMvc.delete("/api/items/$id") { asUser(intruder) }.andExpect { status { isNotFound() } }
        mockMvc.get("/api/items") { asUser(intruder) }.andExpect { jsonPath("$.length()") { value(0) } }
    }

    @Test
    fun `cannot assign another users category`() {
        val owner = newUser()
        val other = newUser()
        val foreignCategory = json.readTree(
            mockMvc.get("/api/categories") { asUser(other) }.andReturn().response.contentAsString,
        )[0]["id"].asLong()

        mockMvc.post("/api/items") {
            asUser(owner)
            jsonBody(subscription("categoryId" to foreignCategory))
        }.andExpect { status { isNotFound() } }
    }

    @Test
    fun `deleting a category leaves its items uncategorised`() {
        val user = newUser()
        val categoryId = json.readTree(
            mockMvc.post("/api/categories") {
                asUser(user)
                jsonBody(mapOf("name" to "Gaming", "color" to "#22c55e"))
            }.andExpect { status { isCreated() } }.andReturn().response.contentAsString,
        )["id"].asLong()
        val itemId = createItem(user, subscription("categoryId" to categoryId))

        mockMvc.delete("/api/categories/$categoryId") { asUser(user) }.andExpect { status { isNoContent() } }
        val item = json.readTree(mockMvc.get("/api/items/$itemId") { asUser(user) }.andReturn().response.contentAsString)
        assertEquals(true, item["category"].isNull)
    }
}
