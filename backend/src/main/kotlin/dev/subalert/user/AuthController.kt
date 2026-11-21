package dev.subalert.user

import com.fasterxml.jackson.annotation.JsonIgnore
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.DateTimeException
import java.time.ZoneId
import java.util.Currency

data class LoginRequest(@field:NotBlank val username: String, @field:NotBlank val password: String)

data class ChangePasswordRequest(
    @field:NotBlank val currentPassword: String,
    @field:Size(min = AdminBootstrap.MIN_PASSWORD_LENGTH, max = 200) val newPassword: String,
)

data class MeResponse(val id: Long, val username: String)

data class CsrfResponse(val headerName: String, val token: String)

@RestController
@RequestMapping("/api/auth")
class AuthController(
    private val authenticationManager: AuthenticationManager,
    private val securityContextRepository: SecurityContextRepository,
    private val userService: UserService,
) {
    /** Touching the token makes Spring Security write the XSRF-TOKEN cookie for the SPA. */
    @GetMapping("/csrf")
    fun csrf(token: CsrfToken) = CsrfResponse(token.headerName, token.token)

    @PostMapping("/login")
    fun login(
        @Valid @RequestBody request: LoginRequest,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse,
    ): MeResponse {
        val authentication = authenticationManager.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(request.username, request.password),
        )
        httpRequest.getSession(false)?.let { httpRequest.changeSessionId() }
        val context = SecurityContextHolder.createEmptyContext().apply { this.authentication = authentication }
        SecurityContextHolder.setContext(context)
        securityContextRepository.saveContext(context, httpRequest, httpResponse)
        val principal = authentication.principal as AppUserPrincipal
        return MeResponse(principal.id, principal.username)
    }

    @GetMapping("/me")
    fun me(@AuthenticationPrincipal principal: AppUserPrincipal) = MeResponse(principal.id, principal.username)

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun changePassword(
        @AuthenticationPrincipal principal: AppUserPrincipal,
        @Valid @RequestBody request: ChangePasswordRequest,
    ) = userService.changePassword(principal.id, request.currentPassword, request.newPassword)
}

data class SettingsDto(
    @field:Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO currency code")
    val currency: String,
    @field:NotBlank val timeZone: String,
    @field:Min(0) @field:Max(365) val warningDays: Int,
    @field:Min(0) @field:Max(365) val dangerDays: Int,
    @field:Min(0) @field:Max(365) val criticalDays: Int,
    @field:Email @field:Size(max = 255) val email: String?,
    val emailNotifications: Boolean,
) {
    @JsonIgnore
    @AssertTrue(message = "thresholds must satisfy critical <= danger <= warning")
    fun isThresholdOrderValid() = dangerDays in criticalDays..warningDays

    @JsonIgnore
    @AssertTrue(message = "must be a valid IANA time zone, e.g. Europe/Berlin")
    fun isTimeZoneValid() = try {
        ZoneId.of(timeZone); true
    } catch (_: DateTimeException) {
        false
    }

    @JsonIgnore
    @AssertTrue(message = "must be a known ISO 4217 currency")
    fun isCurrencyKnown() = runCatching { Currency.getInstance(currency) }.isSuccess

    @JsonIgnore
    @AssertTrue(message = "an email address is required for email notifications")
    fun isEmailPresentWhenEnabled() = !emailNotifications || !email.isNullOrBlank()

    companion object {
        fun from(user: AppUser) = SettingsDto(
            user.currency, user.timeZone, user.warningDays, user.dangerDays, user.criticalDays,
            user.email, user.emailNotifications,
        )
    }
}

@RestController
@RequestMapping("/api/settings")
class SettingsController(private val userService: UserService) {

    @GetMapping
    fun get(@AuthenticationPrincipal principal: AppUserPrincipal) = SettingsDto.from(userService.get(principal.id))

    @PutMapping
    @Transactional
    fun update(
        @AuthenticationPrincipal principal: AppUserPrincipal,
        @Valid @RequestBody dto: SettingsDto,
    ): SettingsDto {
        val user = userService.get(principal.id)
        user.currency = dto.currency
        user.timeZone = dto.timeZone
        user.warningDays = dto.warningDays
        user.dangerDays = dto.dangerDays
        user.criticalDays = dto.criticalDays
        user.email = dto.email?.takeIf { it.isNotBlank() }
        user.emailNotifications = dto.emailNotifications
        return SettingsDto.from(user)
    }
}
