package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface FootballMatchDao {
    @Query("SELECT * FROM football_matches WHERE fetchDate = :date ORDER BY id ASC")
    suspend fun getMatchesByDate(date: String): List<FootballMatch>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(matches: List<FootballMatch>)

    @Query("DELETE FROM football_matches")
    suspend fun clearAllMatches()

    @Query("DELETE FROM football_matches WHERE fetchDate != :date")
    suspend fun deleteOldMatches(date: String)
}
