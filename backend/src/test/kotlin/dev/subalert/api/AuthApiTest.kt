package dev.subalert.api

import dev.subalert.IntegrationTest
import jakarta.servlet.http.Cookie
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import kotlin.test.Test

class AuthApiTest : IntegrationTest() {

    private data class Csrf(val cookie: Cookie, val token: String)

    private fun fetchCsrf(): Csrf {
        val result = mockMvc.get("/api/auth/csrf").andExpect { status { isOk() } }.andReturn()
        val cookie = result.response.getCookie("XSRF-TOKEN")!!
        return Csrf(cookie, cookie.value)
    }

    @Test
    fun `api requires authentication`() {
        mockMvc.get("/api/items").andExpect { status { isUnauthorized() } }
        mockMvc.get("/api/auth/me").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `health endpoint is public`() {
        mockMvc.get("/actuator/health").andExpect {
            status { isOk() }
            jsonPath("$.status") { value("UP") }
        }
    }

    @Test
    fun `login without csrf token is rejected`() {
        val user = newUser()
        mockMvc.post("/api/auth/login") {
            jsonBody(mapOf("username" to user.username, "password" to "password123"))
        }.andExpect { status { isForbidden() } }
    }

    @Test
    fun `authenticated mutation without csrf header is rejected even when the cookie is present`() {
        val user = newUser()
        val csrf = fetchCsrf()
        val session = mockMvc.post("/api/auth/login") {
            cookie(csrf.cookie)
            header("X-XSRF-TOKEN", csrf.token)
            jsonBody(mapOf("username" to user.username, "password" to "password123"))
        }.andExpect { status { isOk() } }.andReturn().request.getSession(false) as MockHttpSession

        mockMvc.post("/api/categories") {
            this.session = session
            cookie(csrf.cookie)
            jsonBody(mapOf("name" to "Sneaky", "color" to "#000000"))
        }.andExpect { status { isForbidden() } }
    }

    @Test
    fun `malformed json returns 400 problem detail`() {
        val user = newUser()
        mockMvc.post("/api/items") {
            asUser(user)
            contentType = org.springframework.http.MediaType.APPLICATION_JSON
            content = "{}"
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.detail") { exists() }
        }
    }

    @Test
    fun `full session login flow with csrf cookie`() {
        val user = newUser()
        val csrf = fetchCsrf()

        val login = mockMvc.post("/api/auth/login") {
            cookie(csrf.cookie)
            header("X-XSRF-TOKEN", csrf.token)
            jsonBody(mapOf("username" to user.username, "password" to "password123"))
        }.andExpect {
            status { isOk() }
            jsonPath("$.username") { value(user.username) }
        }.andReturn()
        val session = login.request.getSession(false) as MockHttpSession

        mockMvc.get("/api/auth/me") { this.session = session }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(user.id!!) }
        }

        mockMvc.post("/api/auth/logout") {
            this.session = session
            cookie(csrf.cookie)
            header("X-XSRF-TOKEN", csrf.token)
        }.andExpect { status { isNoContent() } }

        mockMvc.get("/api/auth/me") { this.session = session }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `wrong password returns 401`() {
        val user = newUser()
        val csrf = fetchCsrf()
        mockMvc.post("/api/auth/login") {
            cookie(csrf.cookie)
            header("X-XSRF-TOKEN", csrf.token)
            jsonBody(mapOf("username" to user.username, "password" to "nope-nope"))
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.detail") { value("Invalid username or password") }
        }
    }

    @Test
    fun `password can be changed with the current password`() {
        val user = newUser()
        mockMvc.put("/api/auth/password") {
            asUser(user)
            jsonBody(mapOf("currentPassword" to "wrong-password", "newPassword" to "new-password-1"))
        }.andExpect { status { isUnauthorized() } }

        mockMvc.put("/api/auth/password") {
            asUser(user)
            jsonBody(mapOf("currentPassword" to "password123", "newPassword" to "short"))
        }.andExpect { status { isBadRequest() } }

        mockMvc.put("/api/auth/password") {
            asUser(user)
            jsonBody(mapOf("currentPassword" to "password123", "newPassword" to "new-password-1"))
        }.andExpect { status { isNoContent() } }

        val csrf = fetchCsrf()
        mockMvc.post("/api/auth/login") {
            cookie(csrf.cookie)
            header("X-XSRF-TOKEN", csrf.token)
            jsonBody(mapOf("username" to user.username, "password" to "new-password-1"))
        }.andExpect { status { isOk() } }
    }
}
