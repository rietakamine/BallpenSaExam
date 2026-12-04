package com.rietakamine.ballpensaexam.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v2 -> v3: per-question points on answer keys. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE answer_keys ADD COLUMN points REAL")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Question-range sections are gone.
        db.execSQL("DROP TABLE IF EXISTS sections")

        db.execSQL("ALTER TABLE answer_keys ADD COLUMN otherPoints REAL")
        db.execSQL("ALTER TABLE answer_keys ADD COLUMN attemptPoints REAL")

        // Carry the old exam-wide values over to the answer-key rows that exist.
        val examOf = "SELECT e.%s FROM exams e JOIN key_sets k ON k.examId = e.id WHERE k.id = answer_keys.keySetId"
        val incorrect = examOf.format("incorrectPoints")
        val correct = examOf.format("correctPoints")
        db.execSQL("UPDATE answer_keys SET otherPoints = ($incorrect) WHERE ($incorrect) != 0")
        db.execSQL("UPDATE answer_keys SET points = ($correct) WHERE points IS NULL AND ($correct) != 1.0")

        db.execSQL("CREATE TABLE IF NOT EXISTS class_sections (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
        db.execSQL("ALTER TABLE students ADD COLUMN sectionId INTEGER REFERENCES class_sections(id) ON UPDATE NO ACTION ON DELETE SET NULL")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_students_sectionId ON students(sectionId)")
    }
}