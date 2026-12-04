package com.rietakamine.ballpensaexam.domain.model

/** [versionIndex]: the sheet's "Key Version" bubble this key answers to (0 = A). Null = none. */
data class KeySetInfo(val id: Long, val name: String, val versionIndex: Int?)