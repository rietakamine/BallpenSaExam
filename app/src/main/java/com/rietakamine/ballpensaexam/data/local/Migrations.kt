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

/** v4 -> v5: a student can belong to several sections. students.sectionId becomes the student_sections table. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Keep the existing assignments aside; dropping students would cascade-delete links made earlier.
        db.execSQL("CREATE TABLE tmp_student_sections AS SELECT id AS studentRowId, sectionId FROM students WHERE sectionId IS NOT NULL")

        db.execSQL("CREATE TABLE students_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, studentId TEXT NOT NULL, name TEXT NOT NULL, email TEXT NOT NULL)")
        db.execSQL("INSERT INTO students_new (id, studentId, name, email) SELECT id, studentId, name, email FROM students")
        db.execSQL("DROP TABLE students")
        db.execSQL("ALTER TABLE students_new RENAME TO students")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_students_studentId ON students(studentId)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS student_sections (" +
                "studentRowId INTEGER NOT NULL, sectionId INTEGER NOT NULL, " +
                "PRIMARY KEY(studentRowId, sectionId), " +
                "FOREIGN KEY(studentRowId) REFERENCES students(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                "FOREIGN KEY(sectionId) REFERENCES class_sections(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_student_sections_sectionId ON student_sections(sectionId)")
        db.execSQL("INSERT OR IGNORE INTO student_sections (studentRowId, sectionId) SELECT studentRowId, sectionId FROM tmp_student_sections")
        db.execSQL("DROP TABLE tmp_student_sections")
    }
}

/** v5 -> v6: exams can live inside a subject. Existing exams stay unsorted (subjectId NULL). */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS subjects (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL)")
        db.execSQL("ALTER TABLE exams ADD COLUMN subjectId INTEGER REFERENCES subjects(id) ON UPDATE NO ACTION ON DELETE SET NULL")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_exams_subjectId ON exams(subjectId)")
    }
}

/** v6 -> v7: custom answer sheets. Settings live on the exam; all NULL for the fixed templates. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE exams ADD COLUMN customChoices INTEGER")
        db.execSQL("ALTER TABLE exams ADD COLUMN customIdDigits INTEGER")
        db.execSQL("ALTER TABLE exams ADD COLUMN customIdMinDigits INTEGER")
        db.execSQL("ALTER TABLE exams ADD COLUMN customKeyVersions INTEGER")
        db.execSQL("ALTER TABLE exams ADD COLUMN customRowsPerBlock INTEGER")
    }
}

/** v7 -> v8: subjects and exams get an id that is the same on every phone, for cloud sync. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE subjects ADD COLUMN syncId TEXT")
        db.execSQL("ALTER TABLE exams ADD COLUMN syncId TEXT")
    }
}
