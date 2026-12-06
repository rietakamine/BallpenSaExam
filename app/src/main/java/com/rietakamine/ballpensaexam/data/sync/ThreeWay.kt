package com.rietakamine.ballpensaexam.data.sync

/** What a sync should do with one item (one student, subject or exam). */
enum class SyncAction {
    NONE,

    /** Copy the app's version to the cloud / sheet. */
    PUSH,

    /** Copy the cloud / sheet version into the app. */
    PULL,

    /** The app deleted it and the other side hasn't touched it since: delete it there too. */
    DELETE_REMOTE,
}

/**
 * Three-way merge of one item. Each argument is a fingerprint of the item's content, or null if it doesn't exist.
 *
 * - [local]: the app now. [remote]: the cloud / sheet now. [base]: what both held at the end of the last sync.
 *
 * The app wins when both sides changed. Nothing is ever deleted from the app by a sync; a deletion
 * only goes app -> cloud, and only when the cloud copy is unchanged since the last sync.
 */
fun decideSync(local: String?, remote: String?, base: String?): SyncAction = when {
    local == null && remote == null -> SyncAction.NONE
    local == null -> if (base != null && remote == base) SyncAction.DELETE_REMOTE else SyncAction.PULL
    remote == null -> SyncAction.PUSH
    local == remote -> SyncAction.NONE
    base == null -> SyncAction.PUSH          // never synced before and they differ: the app wins
    local == base -> SyncAction.PULL         // only the other side changed
    else -> SyncAction.PUSH                  // the app changed (alone, or together with the other side)
}
