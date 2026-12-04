package com.rietakamine.ballpensaexam.data.settings

data class MailSettings(
    val senderEmail: String = "",
    val appPassword: String = "",
    /** Shown as the sender name and used to sign the email. */
    val senderName: String = "",
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 587,
    val attachMarkedSheet: Boolean = true,
    val includeBreakdown: Boolean = true,
) {
    val isConfigured: Boolean get() = senderEmail.isNotBlank() && appPassword.isNotBlank()
}