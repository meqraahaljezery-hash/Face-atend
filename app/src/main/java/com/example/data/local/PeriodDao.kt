package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodDao {
    @Query("SELECT * FROM periods ORDER BY sort_order ASC, check_in_hour ASC, check_in_minute ASC")
    fun observeAllPeriods(): Flow<List<PeriodEntity>>

    @Query("SELECT * FROM periods ORDER BY sort_order ASC, check_in_hour ASC, check_in_minute ASC")
    suspend fun getAllPeriods(): List<PeriodEntity>

    @Query("SELECT COUNT(*) FROM periods")
    suspend fun countPeriods(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeriod(period: PeriodEntity): Long

    @Update
    suspend fun updatePeriod(period: PeriodEntity)

    @Query("DELETE FROM periods WHERE id = :periodId")
    suspend fun deletePeriodById(periodId: Long)
}
