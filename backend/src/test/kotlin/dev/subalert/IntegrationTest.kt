package dev.subalert

import dev.subalert.notification.NotificationMailer
import jakarta.servlet.http.Cookie
import dev.subalert.user.AppUser
import dev.subalert.user.AppUserPrincipal
import dev.subalert.user.UserService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication
import org.springframework.test.web.servlet.MockHttpServletRequestDsl
import org.springframework.test.web.servlet.MockMvc
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

/**
 * Base class for full-stack tests: real PostgreSQL (Testcontainers), Flyway migrations, security and MVC.
 * All subclasses share one Spring context and one database container; each test creates its own user.
 */
@SpringBootTest(properties = ["app.reminders.cron=-"])
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration::class, IntegrationTest.TestBeans::class)
abstract class IntegrationTest {

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var userService: UserService

    @Autowired
    lateinit var json: JsonMapper

    @Autowired
    lateinit var mailer: RecordingMailer

    fun newUser(password: String = "password123"): AppUser =
        userService.createUser("user-${UUID.randomUUID()}", password)

    fun AppUser.principal() = AppUserPrincipal(id!!, username, passwordHash)

    /** Authenticates the request as [user] and adds a matching CSRF cookie/header pair (double-submit). */
    fun MockHttpServletRequestDsl.asUser(user: AppUser) {
        val principal = user.principal()
        with(authentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.authorities)))
        val token = UUID.randomUUID().toString()
        cookie(Cookie("XSRF-TOKEN", token))
        header("X-XSRF-TOKEN", token)
    }

    fun MockHttpServletRequestDsl.jsonBody(body: Any) {
        contentType = org.springframework.http.MediaType.APPLICATION_JSON
        content = json.writeValueAsString(body)
    }

    @TestConfiguration(proxyBeanMethods = false)
    class TestBeans {
        @Bean
        @Primary
        fun fixedClock(): Clock = Clock.fixed(NOW, ZoneOffset.UTC)

        @Bean
        @Primary
        fun recordingMailer() = RecordingMailer()
    }

    companion object {
        /** All integration tests run "today" = 2026-11-21 (UTC). */
        val NOW: Instant = Instant.parse("2026-11-21T10:00:00Z")
    }
}

class RecordingMailer : NotificationMailer {
    data class Mail(val to: String, val subject: String, val body: String)

    override var enabled: Boolean = true
    var failNext: Int = 0
    val sent = mutableListOf<Mail>()

    override fun send(to: String, subject: String, body: String) {
        if (failNext > 0) {
            failNext--
            throw IllegalStateException("SMTP unavailable")
        }
        sent += Mail(to, subject, body)
    }
}
