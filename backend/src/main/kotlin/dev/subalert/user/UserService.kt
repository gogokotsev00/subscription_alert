package dev.subalert.user

import dev.subalert.category.Category
import dev.subalert.category.CategoryRepository
import dev.subalert.config.AppProperties
import dev.subalert.web.ConflictException
import dev.subalert.web.NotFoundException
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class UserService(
    private val users: AppUserRepository,
    private val categories: CategoryRepository,
    private val passwordEncoder: PasswordEncoder,
) {
    @Transactional
    fun createUser(username: String, rawPassword: String): AppUser {
        if (users.findByUsername(username) != null) throw ConflictException("Username already exists")
        val user = users.save(AppUser(username = username, passwordHash = passwordEncoder.encode(rawPassword)!!))
        DEFAULT_CATEGORIES.forEach { (name, color) -> categories.save(Category(user.id!!, name, color)) }
        return user
    }

    @Transactional(readOnly = true)
    fun get(id: Long): AppUser = users.findById(id).orElseThrow { NotFoundException("User not found") }

    @Transactional
    fun changePassword(id: Long, currentPassword: String, newPassword: String) {
        val user = get(id)
        if (!passwordEncoder.matches(currentPassword, user.passwordHash)) {
            throw org.springframework.security.authentication.BadCredentialsException("Wrong password")
        }
        user.passwordHash = passwordEncoder.encode(newPassword)!!
    }

    companion object {
        val DEFAULT_CATEGORIES = listOf(
            "Salary" to "#16a34a",
            "Housing" to "#7c3aed",
            "Utilities" to "#0891b2",
            "Internet & Phone" to "#2563eb",
            "Streaming" to "#db2777",
            "Software" to "#4f46e5",
            "Transport" to "#ea580c",
            "Insurance" to "#0d9488",
            "Other" to "#64748b",
        )
    }
}

/** Creates the initial administrator account on first start when no account exists yet. */
@Component
class AdminBootstrap(
    private val users: AppUserRepository,
    private val userService: UserService,
    private val properties: AppProperties,
) : ApplicationRunner {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) {
        if (users.count() > 0) return
        val bootstrap = properties.bootstrap
        if (bootstrap.adminPassword.isBlank()) {
            log.warn("No user exists and APP_ADMIN_PASSWORD is not set; nobody can log in until it is configured.")
            return
        }
        require(bootstrap.adminPassword.length >= MIN_PASSWORD_LENGTH) {
            "APP_ADMIN_PASSWORD must be at least $MIN_PASSWORD_LENGTH characters long"
        }
        userService.createUser(bootstrap.adminUsername, bootstrap.adminPassword)
        log.info("Created initial user '{}'", bootstrap.adminUsername)
    }

    companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}
