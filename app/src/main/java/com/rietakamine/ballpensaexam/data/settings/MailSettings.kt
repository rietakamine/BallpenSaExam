package com.rietakamine.ballpensaexam.data.settings

/** One sending mailbox. Several can be set up; the mailer moves to the next when one is limited or rejected. */
data class MailAccount(
    val email: String = "",
    val appPassword: String = "",
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 587,
) {
    val isUsable: Boolean get() = email.isNotBlank() && appPassword.isNotBlank()
}

data class MailSettings(
    /** Tried in order. */
    val accounts: List<MailAccount> = listOf(MailAccount()),
    /** Shown as the sender name and used to sign the email. */
    val senderName: String = "",
    val attachMarkedSheet: Boolean = true,
    val includeBreakdown: Boolean = true,
) {
    val usableAccounts: List<MailAccount> get() = accounts.filter { it.isUsable }
    val isConfigured: Boolean get() = usableAccounts.isNotEmpty()
}
