package com.rietakamine.ballpensaexam.data.sync

import java.security.MessageDigest

internal object Hashing {
    /** Short stable fingerprint of [text]. Only used to tell "changed" from "unchanged". */
    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
}
