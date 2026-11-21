package dev.subalert.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@ConfigurationProperties("app")
data class AppProperties(
    val bootstrap: Bootstrap = Bootstrap(),
    val reminders: Reminders = Reminders(),
    val mail: Mail = Mail(),
) {
    data class Bootstrap(
        val adminUsername: String = "admin",
        val adminPassword: String = "",
    )

    data class Reminders(
        val cron: String = "0 0 * * * *",
        val maxEmailAttempts: Int = 5,
    )

    data class Mail(
        val from: String = "",
        val appUrl: String = "http://localhost",
    )
}

@Configuration(proxyBeanMethods = false)
class ClockConfig {
    @Bean
    fun clock(): Clock = Clock.systemUTC()
}
