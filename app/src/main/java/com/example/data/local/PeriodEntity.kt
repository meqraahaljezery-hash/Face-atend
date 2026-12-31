package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * جدول الفترات الدراسية (الصباحية، المسائية، أو أي فترة يضيفها المدير).
 */
@Entity(tableName = "periods")
data class PeriodEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "check_in_hour")
    val checkInHour: Int,
    @ColumnInfo(name = "check_in_minute")
    val checkInMinute: Int,
    @ColumnInfo(name = "check_out_hour")
    val checkOutHour: Int,
    @ColumnInfo(name = "check_out_minute")
    val checkOutMinute: Int,
    @ColumnInfo(name = "grace_minutes")
    val graceMinutes: Int = 15,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0
)
