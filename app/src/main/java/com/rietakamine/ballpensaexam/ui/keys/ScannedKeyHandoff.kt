package com.rietakamine.ballpensaexam.ui.keys

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Carries a scanned answer key from the key-sheet scanner back to the key editor of the same
 * exam. A plain app-wide holder is used instead of the navigation back stack, so the editor
 * gets the answers no matter how the screens were opened or restored.
 */
object ScannedKeyHandoff {
    class Pending(val examId: Long, val masks: List<Int>)

    private val _pending = MutableStateFlow<Pending?>(null)
    val pending: StateFlow<Pending?> = _pending

    fun offer(examId: Long, masks: List<Int>) {
        _pending.value = Pending(examId, masks)
    }

    /** Clears [item] once it has been applied (a newer offer is left alone). */
    fun consume(item: Pending) {
        _pending.compareAndSet(item, null)
    }
}
