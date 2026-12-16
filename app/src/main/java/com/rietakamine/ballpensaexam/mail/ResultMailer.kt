package com.rietakamine.ballpensaexam.mail

import com.rietakamine.ballpensaexam.data.settings.MailAccount
import com.rietakamine.ballpensaexam.data.settings.MailSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import javax.activation.DataHandler
import javax.mail.Authenticator
import javax.mail.AuthenticationFailedException
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.PasswordAuthentication
import javax.mail.SendFailedException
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
    /** [from] is the account that actually sent it. */
    data class Sent(val from: String) : MailResult
    /** Every account's login was rejected. The caller should stop the whole batch. */
    data object AuthFailed : MailResult
    /** Every account hit its sending limit. The caller should stop the whole batch. */
    data object RateLimited : MailResult
    data class Failed(val reason: String) : MailResult
}

class ResultMailer {

    private sealed interface Attempt {
        data object Ok : Attempt
        data object Auth : Attempt
        data object Rate : Attempt
        /** The server refused this message (spam filter, policy). Another account may get it through. */
        data class Reject(val reason: String) : Attempt
        data class Fail(val reason: String) : Attempt
    }

    /** Accounts that were rate-limited or had a bad login during this run. Skipped until [resetBlocked]. */
    private val blocked = ConcurrentHashMap<String, Attempt>()

    /** Call at the start of a send run so every account gets a fresh try. */
    fun resetBlocked() = blocked.clear()

    /**
     * Sends with the first account that works. A rate-limited, rejected or rejected-login account is skipped
     * and the next one is tried. [avoid] (e.g. the account used last time) is moved to the end, so a resend
     * leaves from a different mailbox when there is one.
     */
    suspend fun send(
        settings: MailSettings,
        to: String,
        subject: String,
        body: String,
        attachment: MailAttachment? = null,
        avoid: String? = null,
    ): MailResult {
        val all = settings.usableAccounts
        val ordered = if (avoid != null && all.size > 1) {
            all.filterNot { it.email.equals(avoid, true) } + all.filter { it.email.equals(avoid, true) }
        } else all

        var lastReject: String? = null
        for (account in ordered) {
            if (blocked.containsKey(account.email.lowercase())) continue
            when (val a = attempt(settings, account, to, subject, body, attachment)) {
                Attempt.Ok -> return MailResult.Sent(account.email)
                Attempt.Auth, Attempt.Rate -> blocked[account.email.lowercase()] = a
                is Attempt.Reject -> lastReject = a.reason
                is Attempt.Fail -> return MailResult.Failed(a.reason)
            }
        }
        lastReject?.let { return MailResult.Failed(it) }
        return if (blocked.values.any { it == Attempt.Rate }) MailResult.RateLimited else MailResult.AuthFailed
    }

    /** Sends through one specific account only. Used by the Settings test button. */
    suspend fun sendVia(
        settings: MailSettings,
        account: MailAccount,
        to: String,
        subject: String,
        body: String,
    ): MailResult = when (val a = attempt(settings, account, to, subject, body, null)) {
        Attempt.Ok -> MailResult.Sent(account.email)
        Attempt.Auth -> MailResult.AuthFailed
        Attempt.Rate -> MailResult.RateLimited
        is Attempt.Reject -> MailResult.Failed(a.reason)
        is Attempt.Fail -> MailResult.Failed(a.reason)
    }

    private suspend fun attempt(
        settings: MailSettings, account: MailAccount, to: String, subject: String, body: String,
        attachment: MailAttachment?,
    ): Attempt = withContext(Dispatchers.IO) {
        try {
            Transport.send(buildMessage(settings, account, to, subject, body, attachment))
            Attempt.Ok
        } catch (_: AuthenticationFailedException) {
            Attempt.Auth
        } catch (_: AddressException) {
            Attempt.Fail("Invalid email address: $to")
        } catch (e: MessagingException) {
            classify(e, account.smtpHost)
        } catch (e: Exception) {
            Attempt.Fail(e.message ?: "Unknown error")
        }
    }

    private fun classify(e: MessagingException, host: String): Attempt {
        val text = errorText(e).lowercase()
        return when {
            RATE_HINTS.any { it in text } -> Attempt.Rate
            SPAM_HINTS.any { it in text } -> Attempt.Reject(describe(e, host))
            else -> Attempt.Fail(describe(e, host))
        }
    }

    /** Message of the exception, its causes and SendFailedException's chained exceptions. */
    private fun errorText(e: Throwable): String {
        val parts = mutableListOf<String>()
        var cur: Throwable? = e
        var guard = 0
        while (cur != null && guard++ < 10) {
            cur.message?.let(parts::add)
            if (cur is MessagingException) cur.nextException?.message?.let(parts::add)
            if (cur is SendFailedException) cur.nextException?.message?.let(parts::add)
            cur = cur.cause
        }
        return parts.joinToString(" | ")
    }

    private fun buildMessage(
        s: MailSettings, a: MailAccount, to: String, subject: String, body: String, attachment: MailAttachment?,
    ): MimeMessage {
        val props = Properties().apply {
            put("mail.smtp.host", a.smtpHost)
            put("mail.smtp.port", a.smtpPort.toString())
            put("mail.smtp.auth", "true")
            if (a.smtpPort == 465) {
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
                PasswordAuthentication(a.email, a.appPassword)
        })

        return MimeMessage(session).apply {
            setFrom(InternetAddress(a.email, s.senderName.ifBlank { null }, "UTF-8"))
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

    private companion object {
        val RATE_HINTS = listOf(
            "5.4.5", "daily user sending", "sending limit", "limit exceeded", "rate limit",
            "too many", "quota", "try again later",
        )
        val SPAM_HINTS = listOf(
            "spam", "5.7.1", "suspicious", "unsolicited", "blocked", "rejected", "policy", "denied",
        )
    }
}
