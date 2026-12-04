package com.rietakamine.ballpensaexam.data.local

import androidx.room.TypeConverter

/** Enums are handled by Room itself; only the answer list needs converting. */
class Converters {
    @TypeConverter
    fun fromIntList(value: List<Int>): String = value.joinToString(",")

    @TypeConverter
    fun toIntList(value: String): List<Int> =
        if (value.isEmpty()) emptyList() else value.split(",").map { it.toInt() }
}