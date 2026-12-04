package com.rietakamine.ballpensaexam.mail

import com.rietakamine.ballpensaexam.data.settings.MailSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Properties
import javax.activation.DataHandler
import javax.mail.Authenticator
import javax.mail.AuthenticationFailedException
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.PasswordAuthentication
import javax.mail.Session
import javax.mail.Transport
import javax.mail.internet.AddressException
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.util.ByteArrayDataSource

class MailAttachment(val fileName: String, val mimeType: String, val bytes: ByteArray)

sealed interface MailResult {
    data object Sent : MailResult
    /** Wrong address or App Password. The caller should stop the whole batch. */
    data object AuthFailed : MailResult
    data class Failed(val reason: String) : MailResult
}

class ResultMailer {

    suspend fun send(
        settings: MailSettings,
        to: String,
        subject: String,
        body: String,
        attachment: MailAttachment? = null,
    ): MailResult = withContext(Dispatchers.IO) {
        try {
            Transport.send(buildMessage(settings, to, subject, body, attachment))
            MailResult.Sent
        } catch (_: AuthenticationFailedException) {
            MailResult.AuthFailed
        } catch (_: AddressException) {
            MailResult.Failed("Invalid email address: $to")
        } catch (e: MessagingException) {
            MailResult.Failed(describe(e, settings.smtpHost))
        } catch (e: Exception) {
            MailResult.Failed(e.message ?: "Unknown error")
        }
    }

    private fun buildMessage(
        s: MailSettings, to: String, subject: String, body: String, attachment: MailAttachment?,
    ): MimeMessage {
        val props = Properties().apply {
            put("mail.smtp.host", s.smtpHost)
            put("mail.smtp.port", s.smtpPort.toString())
            put("mail.smtp.auth", "true")
            if (s.smtpPort == 465) {
                put("mail.smtp.ssl.enable", "true")
            } else {
                put("mail.smtp.starttls.enable", "true")
                put("mail.smtp.starttls.required", "true")
            }
            put("mail.smtp.connectiontimeout", "15000")
            put("mail.smtp.timeout", "20000")
            put("mail.smtp.writetimeout", "30000")
        }
        val session = Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication() =
                PasswordAuthentication(s.senderEmail, s.appPassword)
        })

        return MimeMessage(session).apply {
            setFrom(InternetAddress(s.senderEmail, s.senderName.ifBlank { null }, "UTF-8"))
            setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, true))
            setSubject(subject, "UTF-8")
            if (attachment == null) {
                setText(body, "UTF-8")
            } else {
                val text = MimeBodyPart().apply { setText(body, "UTF-8") }
                val file = MimeBodyPart().apply {
                    dataHandler = DataHandler(ByteArrayDataSource(attachment.bytes, attachment.mimeType))
                    fileName = attachment.fileName
                }
                setContent(MimeMultipart().apply { addBodyPart(text); addBodyPart(file) })
            }
        }
    }

    private fun describe(e: Throwable, host: String): String {
        val chain = generateSequence(e) { it.cause }
        return when {
            chain.any { it is UnknownHostException || it is ConnectException } ->
                "Can't reach $host. Check your internet connection."
            chain.any { it is SocketTimeoutException } -> "Connection timed out."
            else -> e.message ?: "Couldn't send"
        }
    }
}