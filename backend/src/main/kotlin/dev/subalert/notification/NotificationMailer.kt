package dev.subalert.notification

import dev.subalert.config.AppProperties
import org.springframework.beans.factory.ObjectProvider
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.stereotype.Component

/** Abstraction over outgoing reminder e-mails so delivery can be swapped or faked in tests. */
interface NotificationMailer {
    val enabled: Boolean
    fun send(to: String, subject: String, body: String)
}

/** SMTP delivery; active only when `MAIL_HOST` and `MAIL_FROM` are configured. */
@Component
class SmtpNotificationMailer(
    private val mailSender: ObjectProvider<JavaMailSender>,
    private val properties: AppProperties,
) : NotificationMailer {

    override val enabled: Boolean
        get() = properties.mail.from.isNotBlank() && mailSender.ifAvailable != null

    override fun send(to: String, subject: String, body: String) {
        val message = SimpleMailMessage().apply {
            from = properties.mail.from
            setTo(to)
            this.subject = subject
            text = "$body\n\nOpen Subscription Alert: ${properties.mail.appUrl}"
        }
        mailSender.getObject().send(message)
    }
}
