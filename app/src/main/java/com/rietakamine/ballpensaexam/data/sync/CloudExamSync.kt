package com.rietakamine.ballpensaexam.data.sync

import androidx.room.withTransaction
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import com.rietakamine.ballpensaexam.data.local.AppDatabase
import com.rietakamine.ballpensaexam.data.local.entity.AnswerKeyEntity
import com.rietakamine.ballpensaexam.data.local.entity.ExamEntity
import com.rietakamine.ballpensaexam.data.local.entity.KeySetEntity
import com.rietakamine.ballpensaexam.data.local.entity.SubjectEntity
import com.rietakamine.ballpensaexam.domain.model.TemplateType
import java.util.UUID
import kotlinx.coroutines.tasks.await

/**
 * Subjects, exams and their answer keys <-> Firebase Firestore, under users/{uid}.
 * Merged item by item with [decideSync]: the app wins a clash, and a sync never deletes anything from the app
 * (so it can't take scanned sheets with it). Scans and scanned images are not synced.
 */
class CloudExamSync(
    private val db: AppDatabase,
    private val baseline: BaselineStore,
) {
    data class Report(val fromCloud: Int, val toCloud: Int, val removedFromCloud: Int)

    private val syncDao = db.syncDao()
    private val subjectDao = db.subjectDao()
    private val examDao = db.examDao()
    private val keySetDao = db.keySetDao()
    private val keyDao = db.answerKeyDao()

    private class Local(val subjects: List<SubjectSnap>, val exams: List<ExamSnap>)

    private suspend fun ensureSyncIds() {
        syncDao.allSubjects().filter { it.syncId == null }.forEach { syncDao.setSubjectSyncId(it.id, UUID.randomUUID().toString()) }
        syncDao.allExams().filter { it.syncId == null }.forEach { syncDao.setExamSyncId(it.id, UUID.randomUUID().toString()) }
    }

    private suspend fun readLocal(): Local {
        ensureSyncIds()
        val subjects = syncDao.allSubjects()
        val subjectSync = subjects.mapNotNull { s -> s.syncId?.let { s.id to it } }.toMap()
        val setsByExam = syncDao.allKeySets().groupBy { it.examId }
        val rowsBySet = syncDao.allAnswerKeys().groupBy { it.keySetId }
        val exams = syncDao.allExams().mapNotNull { e ->
            val id = e.syncId ?: return@mapNotNull null
            ExamSnap(
                syncId = id,
                name = e.name,
                template = e.template.name,
                questionCount = e.questionCount,
                floorAtZero = e.floorAtZero,
                createdAt = e.createdAt,
                subjectSyncId = e.subjectId?.let { subjectSync[it] },
                customChoices = e.customChoices,
                customIdDigits = e.customIdDigits,
                customIdMinDigits = e.customIdMinDigits,
                customKeyVersions = e.customKeyVersions,
                customRowsPerBlock = e.customRowsPerBlock,
                keySets = setsByExam[e.id].orEmpty().map { k ->
                    KeySetSnap(
                        name = k.name,
                        versionIndex = k.versionIndex,
                        position = k.position,
                        rows = rowsBySet[k.id].orEmpty().sortedBy { it.questionNumber }.map {
                            KeyRowSnap(it.questionNumber, it.correctMask, it.points, it.otherPoints, it.attemptPoints)
                        },
                    )
                },
            )
        }
        return Local(
            subjects = subjects.mapNotNull { s -> s.syncId?.let { SubjectSnap(it, s.name, s.createdAt) } },
            exams = exams,
        )
    }

    /** Changes when any subject, exam or key changes. Used to skip auto-syncs when nothing is new. */
    suspend fun localFingerprint(): String {
        val l = readLocal()
        return Hashing.sha256(
            (l.subjects.map { it.syncId + it.fingerprint() } + l.exams.map { it.syncId + it.fingerprint() })
                .sorted().joinToString(",")
        )
    }

    private fun userDoc(uid: String): DocumentReference =
        FirebaseFirestore.getInstance().collection("users").document(uid)

    suspend fun sync(uid: String): Report {
        var local = readLocal()

        // ---- read the cloud copy (from the server, never from a stale cache) ----
        val user = userDoc(uid)
        val remoteSubjects = user.collection("subjects").get(Source.SERVER).await().documents
            .mapNotNull { d -> d.data?.let { SubjectSnap.fromMap(d.id, it) } }
        val remoteExams = user.collection("exams").get(Source.SERVER).await().documents
            .mapNotNull { d -> d.data?.let { ExamSnap.fromMap(d.id, it) } }

        // ---- the same subject made separately on two phones: join them by name instead of duplicating ----
        val remoteSubjectIds = remoteSubjects.map { it.syncId }.toSet()
        val localSubjectIds = local.subjects.map { it.syncId }.toSet()
        val taken = mutableSetOf<Long>()
        var adopted = false
        for (r in remoteSubjects) {
            if (r.syncId in localSubjectIds) continue
            val match = syncDao.allSubjects().firstOrNull {
                it.id !in taken && it.syncId !in remoteSubjectIds && it.name.equals(r.name, ignoreCase = true)
            } ?: continue
            syncDao.setSubjectSyncId(match.id, r.syncId)
            taken += match.id
            adopted = true
        }
        if (adopted) local = readLocal()

        // ---- decide ----
        val base = baseline.load("exams:$uid")
        val localSubjects = local.subjects.associateBy { it.syncId }
        val cloudSubjects = remoteSubjects.associateBy { it.syncId }
        val localExams = local.exams.associateBy { it.syncId }
        val cloudExams = remoteExams.associateBy { it.syncId }

        val pullSubjects = mutableListOf<SubjectSnap>()
        val pushSubjects = mutableListOf<SubjectSnap>()
        val dropSubjects = mutableListOf<String>()
        for (id in localSubjects.keys + cloudSubjects.keys) {
            when (decideSync(localSubjects[id]?.fingerprint(), cloudSubjects[id]?.fingerprint(), base["s:$id"])) {
                SyncAction.PULL -> pullSubjects += cloudSubjects.getValue(id)
                SyncAction.PUSH -> pushSubjects += localSubjects.getValue(id)
                SyncAction.DELETE_REMOTE -> dropSubjects += id
                SyncAction.NONE -> Unit
            }
        }
        val pullExams = mutableListOf<ExamSnap>()
        val pushExams = mutableListOf<ExamSnap>()
        val dropExams = mutableListOf<String>()
        for (id in localExams.keys + cloudExams.keys) {
            when (decideSync(localExams[id]?.fingerprint(), cloudExams[id]?.fingerprint(), base["e:$id"])) {
                SyncAction.PULL -> pullExams += cloudExams.getValue(id)
                SyncAction.PUSH -> pushExams += localExams.getValue(id)
                SyncAction.DELETE_REMOTE -> dropExams += id
                SyncAction.NONE -> Unit
            }
        }

        // ---- cloud -> app (one transaction, so a failure leaves nothing half-applied) ----
        var pulled = 0
        if (pullSubjects.isNotEmpty() || pullExams.isNotEmpty()) {
            db.withTransaction {
                pullSubjects.forEach { applySubject(it) }
                val subjectIdBySync = syncDao.allSubjects().mapNotNull { s -> s.syncId?.let { it to s.id } }.toMap()
                pullExams.forEach { if (applyExam(it, subjectIdBySync)) pulled++ }
            }
            pulled += pullSubjects.size
        }

        // ---- app -> cloud ----
        // data == null means delete.
        class Op(val ref: DocumentReference, val data: Map<String, Any?>?)
        val ops = mutableListOf<Op>()
        pushSubjects.forEach { ops.add(Op(user.collection("subjects").document(it.syncId), it.toMap())) }
        pushExams.forEach { ops.add(Op(user.collection("exams").document(it.syncId), it.toMap())) }
        dropSubjects.forEach { ops.add(Op(user.collection("subjects").document(it), null)) }
        dropExams.forEach { ops.add(Op(user.collection("exams").document(it), null)) }
        ops.chunked(400).forEach { chunk ->
            val batch: WriteBatch = FirebaseFirestore.getInstance().batch()
            chunk.forEach { op -> if (op.data == null) batch.delete(op.ref) else batch.set(op.ref, op.data) }
            batch.commit().await()
        }

        // ---- remember how everything looks now ----
        val after = readLocal()
        val newBase = HashMap<String, String>()
        after.subjects.forEach { newBase["s:${it.syncId}"] = it.fingerprint() }
        after.exams.forEach { newBase["e:${it.syncId}"] = it.fingerprint() }
        baseline.save("exams:$uid", newBase)

        return Report(
            fromCloud = pulled,
            toCloud = pushSubjects.size + pushExams.size,
            removedFromCloud = dropSubjects.size + dropExams.size,
        )
    }

    private suspend fun applySubject(s: SubjectSnap) {
        val existing = syncDao.allSubjects().firstOrNull { it.syncId == s.syncId }
        if (existing != null) subjectDao.update(existing.copy(name = s.name, createdAt = s.createdAt))
        else subjectDao.insert(SubjectEntity(name = s.name, createdAt = s.createdAt, syncId = s.syncId))
    }

    /** Returns false when the exam uses a sheet template this version of the app doesn't know. */
    private suspend fun applyExam(e: ExamSnap, subjectIdBySync: Map<String, Long>): Boolean {
        val template = runCatching { TemplateType.valueOf(e.template) }.getOrNull() ?: return false
        val subjectId = e.subjectSyncId?.let { subjectIdBySync[it] }
        val existing = syncDao.allExams().firstOrNull { it.syncId == e.syncId }
        val base = existing ?: ExamEntity(name = e.name, template = template, questionCount = e.questionCount)
        val entity = base.copy(
            name = e.name,
            template = template,
            questionCount = e.questionCount,
            floorAtZero = e.floorAtZero,
            createdAt = e.createdAt,
            subjectId = subjectId,
            customChoices = e.customChoices,
            customIdDigits = e.customIdDigits,
            customIdMinDigits = e.customIdMinDigits,
            customKeyVersions = e.customKeyVersions,
            customRowsPerBlock = e.customRowsPerBlock,
            syncId = e.syncId,
        )
        val examId = if (existing != null) { examDao.update(entity); existing.id } else examDao.insert(entity)

        // Key sets are matched by position and updated in place, so scans keep pointing at their key.
        val localSets = keySetDao.getForExam(examId)
        e.keySets.forEachIndexed { i, k ->
            val local = localSets.getOrNull(i)
            val setId = if (local != null) {
                keySetDao.update(local.copy(name = k.name, versionIndex = k.versionIndex, position = k.position))
                local.id
            } else {
                keySetDao.insert(KeySetEntity(examId = examId, name = k.name, versionIndex = k.versionIndex, position = k.position))
            }
            keyDao.deleteForKeySet(setId)
            keyDao.upsertAll(k.rows.map { AnswerKeyEntity(setId, it.q, it.mask, it.points, it.other, it.attempt) })
        }
        if (e.keySets.isNotEmpty()) localSets.drop(e.keySets.size).forEach { keySetDao.delete(it) }
        return true
    }
}
