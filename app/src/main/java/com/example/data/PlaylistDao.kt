package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlist_items ORDER BY id ASC")
    fun getAllItems(): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE category = :category ORDER BY id ASC")
    fun getItemsByCategory(category: String): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE isFavorite = 1 ORDER BY id ASC")
    fun getFavoriteItems(): Flow<List<PlaylistItem>>

    @Query("SELECT groupName FROM playlist_items WHERE category = :category GROUP BY groupName ORDER BY MIN(id) ASC")
    fun getGroupsByCategory(category: String): Flow<List<String>>

    @Query("SELECT * FROM playlist_items WHERE category = :category AND groupName = :groupName ORDER BY id ASC")
    fun getItemsByCategoryAndGroup(category: String, groupName: String): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE title LIKE '%' || :query || '%' OR groupName LIKE '%' || :query || '%'")
    fun searchItems(query: String): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE category = :category AND (title LIKE '%' || :query || '%' OR groupName LIKE '%' || :query || '%')")
    fun searchItemsByCategory(category: String, query: String): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE isFavorite = 1 AND (title LIKE '%' || :query || '%' OR groupName LIKE '%' || :query || '%')")
    fun searchFavoriteItems(query: String): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE category IN ('MOVIE', 'SERIES')")
    suspend fun getMoviesAndSeriesDirect(): List<PlaylistItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<PlaylistItem>)

    @Query("UPDATE playlist_items SET isFavorite = :isFavorite WHERE id = :itemId")
    suspend fun toggleFavorite(itemId: Int, isFavorite: Boolean)

    @Query("DELETE FROM playlist_items WHERE category = 'LIVE' AND url NOT LIKE 'cs3://%'")
    suspend fun clearLegacyNonPluginLiveItems()

    @Query("DELETE FROM playlist_items")
    suspend fun clearPlaylist()

    @androidx.room.Transaction
    suspend fun replacePlaylist(items: List<PlaylistItem>) {
        clearPlaylist()
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }

    @Query("SELECT COUNT(*) FROM playlist_items")
    suspend fun countItems(): Int

    @Query("SELECT COUNT(*) FROM playlist_items WHERE category = :category")
    suspend fun countItemsByCategory(category: String): Int
}
