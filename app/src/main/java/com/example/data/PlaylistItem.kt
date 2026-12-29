package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.io.Serializable

@Entity(
    tableName = "playlist_items",
    indices = [
        Index(value = ["category"]),
        Index(value = ["groupName"]),
        Index(value = ["isFavorite"])
    ]
)
data class PlaylistItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val url: String,
    val logoUrl: String = "",
    val category: String = "LIVE", // LIVE, MOVIE, SERIES
    val groupName: String = "Default", // Group title from M3U (e.g. Sports, News, Movies)
    val isFavorite: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
) : Serializable

fun PlaylistItem.toRenderMediaItem(): RenderMediaItem {
    return RenderMediaItem(
        name = title,
        posterUrl = logoUrl,
        slug = url,
        subjectId = id.toString(),
        badge = groupName,
        rating = "8.0",
        year = "2026",
        overview = if (groupName.isNotBlank() && groupName != "Default") groupName else title,
        backdropUrl = logoUrl,
        category = category
    )
}

