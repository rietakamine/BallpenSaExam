package com.rietakamine.ballpensaexam.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.rietakamine.ballpensaexam.data.local.dao.*
import com.rietakamine.ballpensaexam.data.local.entity.*

@Database(
    entities = [
        ExamEntity::class, KeySetEntity::class, AnswerKeyEntity::class,
        ClassSectionEntity::class, StudentEntity::class, ScanEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun examDao(): ExamDao
    abstract fun keySetDao(): KeySetDao
    abstract fun answerKeyDao(): AnswerKeyDao
    abstract fun classSectionDao(): ClassSectionDao
    abstract fun studentDao(): StudentDao
    abstract fun scanDao(): ScanDao
}