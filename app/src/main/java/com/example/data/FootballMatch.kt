package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.Serializable

@Entity(tableName = "football_matches")
data class FootballMatch(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val homeTeam: String,
    val awayTeam: String,
    val matchTime: String,
    val leagueName: String,
    val score: String,
    val status: String, // "LIVE", "UPCOMING", "FINISHED"
    val matchMinute: String,
    val commentator: String,
    val channel: String,
    val stadium: String,
    val humidity: String,
    val referee: String,
    val fetchDate: String // "yyyy-MM-dd"
) : Serializable
