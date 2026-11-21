package dev.subalert.user

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.stereotype.Service
import java.time.Instant
import java.time.ZoneId

@Entity
@Table(name = "app_user")
class AppUser(
    @Column(nullable = false, unique = true)
    var username: String,

    @Column(name = "password_hash", nullable = false)
    var passwordHash: String,

    var email: String? = null,

    @Column(nullable = false)
    var currency: String = "EUR",

    @Column(name = "time_zone", nullable = false)
    var timeZone: String = "UTC",

    @Column(name = "warning_days", nullable = false)
    var warningDays: Int = 14,

    @Column(name = "danger_days", nullable = false)
    var dangerDays: Int = 7,

    @Column(name = "critical_days", nullable = false)
    var criticalDays: Int = 3,

    @Column(name = "email_notifications", nullable = false)
    var emailNotifications: Boolean = false,

    @Column(name = "created_at", nullable = false, updatable = false)
    var createdAt: Instant = Instant.now(),

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
) {
    fun zoneId(): ZoneId = ZoneId.of(timeZone)

    fun alertThresholds() = AlertThresholds(warningDays, dangerDays, criticalDays)
}

/** Day thresholds that drive the colour coding of upcoming payments. */
data class AlertThresholds(val warningDays: Int, val dangerDays: Int, val criticalDays: Int)

interface AppUserRepository : JpaRepository<AppUser, Long> {
    fun findByUsername(username: String): AppUser?
}

/** Authenticated principal stored in the HTTP session. */
data class AppUserPrincipal(
    val id: Long,
    private val username: String,
    private val passwordHash: String,
) : UserDetails {
    override fun getAuthorities(): Collection<GrantedAuthority> = listOf(SimpleGrantedAuthority("ROLE_USER"))
    override fun getPassword(): String = passwordHash
    override fun getUsername(): String = username
}

@Service
class AppUserDetailsService(private val users: AppUserRepository) : UserDetailsService {
    override fun loadUserByUsername(username: String): UserDetails {
        val user = users.findByUsername(username) ?: throw UsernameNotFoundException("Unknown user")
        return AppUserPrincipal(user.id!!, user.username, user.passwordHash)
    }
}
