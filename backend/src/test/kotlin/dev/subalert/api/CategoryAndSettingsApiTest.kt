package dev.subalert.api

import dev.subalert.IntegrationTest
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import kotlin.test.Test

class CategoryAndSettingsApiTest : IntegrationTest() {

    @Test
    fun `new users get default categories`() {
        val user = newUser()
        mockMvc.get("/api/categories") { asUser(user) }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(9) }
            jsonPath("$[?(@.name == 'Housing')].color") { value("#7c3aed") }
        }
    }

    @Test
    fun `category names are unique per user and colours validated`() {
        val user = newUser()
        mockMvc.post("/api/categories") {
            asUser(user)
            jsonBody(mapOf("name" to "housing", "color" to "#000000"))
        }.andExpect { status { isConflict() } }

        mockMvc.post("/api/categories") {
            asUser(user)
            jsonBody(mapOf("name" to "Pets", "color" to "red"))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.errors.color") { exists() }
        }

        mockMvc.post("/api/categories") {
            asUser(user)
            jsonBody(mapOf("name" to "Pets", "color" to "#AABBCC"))
        }.andExpect {
            status { isCreated() }
            jsonPath("$.color") { value("#aabbcc") }
        }
    }

    @Test
    fun `settings can be read and updated`() {
        val user = newUser()
        mockMvc.get("/api/settings") { asUser(user) }.andExpect {
            status { isOk() }
            jsonPath("$.currency") { value("EUR") }
            jsonPath("$.warningDays") { value(14) }
            jsonPath("$.thresholdOrderValid") { doesNotExist() }
        }

        mockMvc.put("/api/settings") {
            asUser(user)
            jsonBody(
                mapOf(
                    "currency" to "USD", "timeZone" to "America/New_York", "warningDays" to 10,
                    "dangerDays" to 5, "criticalDays" to 1, "email" to "me@example.com", "emailNotifications" to true,
                ),
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.currency") { value("USD") }
            jsonPath("$.timeZone") { value("America/New_York") }
        }
    }

    @Test
    fun `invalid settings are rejected`() {
        val user = newUser()
        mockMvc.put("/api/settings") {
            asUser(user)
            jsonBody(
                mapOf(
                    "currency" to "XYZ", "timeZone" to "Mars/Base", "warningDays" to 3,
                    "dangerDays" to 5, "criticalDays" to 1, "email" to null, "emailNotifications" to true,
                ),
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.errors.currencyKnown") { exists() }
            jsonPath("$.errors.timeZoneValid") { exists() }
            jsonPath("$.errors.thresholdOrderValid") { exists() }
            jsonPath("$.errors.emailPresentWhenEnabled") { exists() }
        }
    }
}
