package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * كيان سجل الحضور المخزن في جدول `attendance`.
 * يدعم الفترات المتعددة، وقت الدخول والخروج بدقة الثانية، وفارق الوقت بالثواني للترتيب العادل بين الطلاب.
 */
@Entity(
    tableName = "attendance",
    foreignKeys = [
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["student_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["student_id"]),
        Index(value = ["date_key"]),
        Index(value = ["period_id"])
    ]
)
data class AttendanceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "student_id")
    val studentId: Long,
    @ColumnInfo(name = "student_name")
    val studentName: String,
    @ColumnInfo(name = "registration_number")
    val registrationNumber: String,
    val timestamp: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "date_key")
    val dateKey: String,
    @ColumnInfo(name = "similarity_score")
    val similarityScore: Float,
    val status: String = STATUS_PRESENT,
    @ColumnInfo(name = "late_minutes")
    val lateMinutes: Int = 0,
    @ColumnInfo(name = "session_name")
    val sessionName: String = "",
    @ColumnInfo(name = "period_id")
    val periodId: Long = 0,
    @ColumnInfo(name = "period_name")
    val periodName: String = "",
    @ColumnInfo(name = "check_in_timestamp")
    val checkInTimestamp: Long = timestamp,
    @ColumnInfo(name = "check_out_timestamp")
    val checkOutTimestamp: Long? = null,
    @ColumnInfo(name = "worked_minutes")
    val workedMinutes: Int = 0,
    @ColumnInfo(name = "check_in_delay_seconds")
    val checkInDelaySeconds: Long = 0L,
    val score: Double = 100.0
) {
    val isLate: Boolean
        get() = lateMinutes > 0 || status == STATUS_LATE || status == "متأخر"

    val hasCheckedOut: Boolean
        get() = checkOutTimestamp != null

    companion object {
        const val STATUS_PRESENT = "PRESENT"
        const val STATUS_LATE = "LATE"
        const val STATUS_ABSENT = "ABSENT"
        const val STATUS_EARLY_DEPARTURE = "EARLY_DEPARTURE"
        const val STATUS_ON_LEAVE = "ON_LEAVE"
        const val STATUS_EXCUSED = "EXCUSED"
    }
}
