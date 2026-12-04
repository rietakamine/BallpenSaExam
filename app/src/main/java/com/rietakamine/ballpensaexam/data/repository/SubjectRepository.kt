package com.rietakamine.ballpensaexam.data.repository

import com.rietakamine.ballpensaexam.data.local.dao.SubjectDao
import com.rietakamine.ballpensaexam.data.local.entity.SubjectEntity
import com.rietakamine.ballpensaexam.data.local.relation.SubjectWithStats
import kotlinx.coroutines.flow.Flow

class SubjectRepository(private val dao: SubjectDao) {
    fun observeSubjects(): Flow<List<SubjectWithStats>> = dao.observeWithStats()
    fun observeAll(): Flow<List<SubjectEntity>> = dao.observeAll()
    fun observeSubject(id: Long): Flow<SubjectEntity?> = dao.observeById(id)

    /** Returns the new id, or null when the name is blank or already used (case-insensitive). */
    suspend fun create(name: String): Long? {
        val clean = name.trim()
        if (clean.isEmpty() || dao.findByName(clean) != null) return null
        return dao.insert(SubjectEntity(name = clean))
    }

    /** Returns false when the name is blank or taken by a different subject. */
    suspend fun rename(subject: SubjectEntity, name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        val clash = dao.findByName(clean)
        if (clash != null && clash.id != subject.id) return false
        dao.update(subject.copy(name = clean))
        return true
    }

    /** Its exams are kept and become unsorted. */
    suspend fun delete(subject: SubjectEntity) = dao.delete(subject)
}
