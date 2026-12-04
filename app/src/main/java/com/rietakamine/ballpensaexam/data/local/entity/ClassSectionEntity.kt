package com.rietakamine.ballpensaexam.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A class section: a named group of students ("Section A", "10-Newton"). */
@Entity(tableName = "class_sections")
data class ClassSectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)