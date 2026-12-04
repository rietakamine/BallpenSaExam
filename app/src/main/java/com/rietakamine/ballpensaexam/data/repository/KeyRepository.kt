package com.rietakamine.ballpensaexam.data.repository

import androidx.room.withTransaction
import com.rietakamine.ballpensaexam.data.local.AppDatabase
import com.rietakamine.ballpensaexam.data.local.entity.AnswerKeyEntity
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity
import com.rietakamine.ballpensaexam.data.local.relation.KeySetWithCount
import com.rietakamine.ballpensaexam.domain.model.AnswerKey
import kotlinx.coroutines.flow.Flow

/** Key sets and their answers. Masks: list index 0 = question 1, 0 = not set. */
class KeyRepository(private val db: AppDatabase) {
    private val keySetDao = db.keySetDao()
    private val keyDao = db.answerKeyDao()

    fun observeKeySets(examId: Long): Flow<List<KeySetWithCount>> = keySetDao.observeWithCount(examId)
    suspend fun getKeySets(examId: Long): List<KeySetEntity> = keySetDao.getForExam(examId)

    suspend fun addKeySet(examId: Long, name: String, versionIndex: Int?): Long =
        keySetDao.insert(
            KeySetEntity(
                examId = examId, name = name.trim(), versionIndex = versionIndex,
                position = keySetDao.nextPosition(examId),
            )
        )

    suspend fun updateKeySet(set: KeySetEntity) = keySetDao.update(set)

    /** The last key set can't be deleted. Returns false when refused. */
    suspend fun deleteKeySet(set: KeySetEntity): Boolean = db.withTransaction {
        if (keySetDao.getForExam(set.examId).size <= 1) false
        else { keySetDao.delete(set); true }
    }



    /** Partial keys can be saved (as a draft). Scanning stays disabled until all are set. */


    private fun toKey(rows: Map<Int, AnswerKeyEntity>, n: Int) = AnswerKey(
        masks = List(n) { rows[it + 1]?.correctMask ?: 0 },
        points = List(n) { rows[it + 1]?.points },
        otherPoints = List(n) { rows[it + 1]?.otherPoints },
        attemptPoints = List(n) { rows[it + 1]?.attemptPoints },
    )

    suspend fun getKey(keySetId: Long, questionCount: Int): AnswerKey =
        toKey(keyDao.getForKeySet(keySetId).associateBy { it.questionNumber }, questionCount)

    /** Partial keys can be saved as drafts. Scanning stays off until every key is complete. */
    suspend fun saveKey(keySetId: Long, key: AnswerKey) = db.withTransaction {
        keyDao.deleteForKeySet(keySetId)
        keyDao.upsertAll(
            key.masks.indices.mapNotNull { i ->
                AnswerKeyEntity(
                    keySetId, i + 1, key.masks[i],
                    key.points.getOrNull(i), key.otherPoints.getOrNull(i), key.attemptPoints.getOrNull(i),
                ).takeIf {
                    it.correctMask != 0 || it.points != null || it.otherPoints != null || it.attemptPoints != null
                }
            }
        )
    }

    suspend fun getAllKeys(examId: Long, questionCount: Int): Map<Long, AnswerKey> {
        val rows = keyDao.getForExam(examId).groupBy { it.keySetId }
        return keySetDao.getForExam(examId).associate { set ->
            set.id to toKey(rows[set.id].orEmpty().associateBy { it.questionNumber }, questionCount)
        }
    }
}