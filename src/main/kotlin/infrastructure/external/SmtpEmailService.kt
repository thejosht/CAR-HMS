package infrastructure.external

import application.services.EmailService
import application.services.ExternalServiceUnavailable
import domain.hikermanagement.HikerRepository
import domain.notifications.Notification
import org.springframework.mail.MailException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender

class SmtpEmailService(
    private val hikers: HikerRepository,
    private val mail: JavaMailSender,
    private val senderAddress: String,
) : EmailService {
    override fun send(notification: Notification) {
        val recipient = hikers.findById(notification.recipientId)?.profile?.email
            ?: throw ExternalServiceUnavailable("Email")
        val message = SimpleMailMessage().apply {
            setFrom(senderAddress)
            setTo(recipient)
            subject = notification.subject.replace(Regex("[\r\n]+"), " ")
            text = notification.body + if (notification.weatherWarning != null) {
                "\n\nForecast data: Open-Meteo (https://open-meteo.com/)."
            } else ""
        }
        try {
            mail.send(message)
        } catch (_: MailException) {
            throw ExternalServiceUnavailable("Email")
        }
    }
}
