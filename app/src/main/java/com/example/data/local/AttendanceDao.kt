package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance ORDER BY check_in_timestamp DESC")
    fun observeAllAttendance(): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE date_key = :dateKey ORDER BY check_in_timestamp DESC")
    fun observeAttendanceForDate(dateKey: String): Flow<List<AttendanceEntity>>

    @Query("SELECT * FROM attendance WHERE student_id = :studentId ORDER BY check_in_timestamp DESC")
    fun observeAttendanceForStudent(studentId: Long): Flow<List<AttendanceEntity>>

    @Query(
        "SELECT * FROM attendance WHERE student_id = :studentId AND date_key = :dateKey AND period_id = :periodId LIMIT 1"
    )
    suspend fun findRecord(studentId: Long, dateKey: String, periodId: Long): AttendanceEntity?

    @Query("SELECT student_id FROM attendance WHERE date_key = :dateKey")
    suspend fun getPresentStudentIdsForDate(dateKey: String): List<Long>

    @Query("SELECT EXISTS(SELECT 1 FROM attendance WHERE student_id = :studentId AND date_key = :dateKey)")
    suspend fun isStudentPresentOnDate(studentId: Long, dateKey: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendance(record: AttendanceEntity): Long

    @Update
    suspend fun updateAttendance(record: AttendanceEntity)

    @Query("DELETE FROM attendance WHERE id = :recordId")
    suspend fun deleteById(recordId: Long)

    @Query("DELETE FROM attendance WHERE date_key = :dateKey")
    suspend fun deleteByDate(dateKey: String)
}
