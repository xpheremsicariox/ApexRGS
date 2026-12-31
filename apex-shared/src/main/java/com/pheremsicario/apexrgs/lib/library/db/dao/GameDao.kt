/*
 * GameDao.kt
 *
 * Copyright (C) 2017 Retrograde Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.pheremsicario.apexrgs.lib.library.db.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.pheremsicario.apexrgs.lib.library.db.entity.Game
import kotlinx.coroutines.flow.Flow

// Only presentation queries filter copies. If the primary is removed, show one backup until rescan.
internal const val VISIBLE_GAME = """
    (games.duplicateOf IS NULL OR (
        games.duplicateOf NOT IN (SELECT id FROM games) AND
        games.id = (SELECT min(other.id) FROM games AS other WHERE other.duplicateOf = games.duplicateOf)
    ))
"""

@Dao
interface GameDao {
    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun selectById(id: Int): Game?

    @Query("SELECT id FROM games")
    fun selectIds(): List<Int>

    @Query("SELECT id, fileUri, systemId FROM games WHERE fileUri IN (:uris)")
    fun selectIndexedGames(uris: List<String>): List<IndexedGame>

    @Query("SELECT * FROM games WHERE id IN (:ids)")
    fun selectByIds(ids: List<Int>): List<Game>

    @Query("SELECT * FROM games ORDER BY COALESCE(customName, title) ASC, id DESC")
    fun selectAll(): List<Game>

    @Query("SELECT * FROM games WHERE $VISIBLE_GAME ORDER BY COALESCE(customName, title) ASC, id DESC")
    fun selectVisible(): List<Game>

    @Query("UPDATE games SET duplicateOf = :primaryId WHERE id = :id")
    fun markDuplicate(
        id: Int,
        primaryId: Int?,
    )

    @Query("SELECT * FROM games WHERE fileUri IN (:uris)")
    fun selectByFileUris(uris: List<String>): List<Game>

    @Query("SELECT * FROM games WHERE $VISIBLE_GAME AND isFavorite = 1 ORDER BY COALESCE(customName, title) ASC")
    fun selectFavorites(): PagingSource<Int, Game>

    @Query(
        """
        SELECT * FROM games WHERE $VISIBLE_GAME AND lastPlayedAt IS NOT NULL AND isFavorite = 0
        ORDER BY lastPlayedAt DESC LIMIT :limit
        """,
    )
    fun selectFirstUnfavoriteRecents(limit: Int): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE $VISIBLE_GAME AND isFavorite = 1 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun selectFirstFavoritesRecents(limit: Int): Flow<List<Game>>

    @Query(
        "SELECT * FROM games WHERE $VISIBLE_GAME AND lastPlayedAt IS NOT NULL ORDER BY lastPlayedAt DESC LIMIT :limit",
    )
    suspend fun asyncSelectFirstRecents(limit: Int): List<Game>

    @Query(
        """
        SELECT * FROM games WHERE $VISIBLE_GAME AND lastPlayedAt IS NOT NULL
        ORDER BY lastPlayedAt DESC, id DESC LIMIT :limit
        """,
    )
    fun observeRecents(limit: Int): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE $VISIBLE_GAME AND isFavorite = 1 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun selectFirstFavorites(limit: Int): Flow<List<Game>>

    @Query("SELECT * FROM games WHERE $VISIBLE_GAME AND lastPlayedAt IS NULL LIMIT :limit")
    fun selectFirstNotPlayed(limit: Int): Flow<List<Game>>

    @Query(
        """
        SELECT * FROM games WHERE $VISIBLE_GAME AND systemId = :systemId
        ORDER BY COALESCE(customName, title) ASC, id DESC
        """,
    )
    fun selectBySystem(systemId: String): PagingSource<Int, Game>

    @Query(
        """
        SELECT * FROM games WHERE $VISIBLE_GAME AND systemId IN (:systemIds)
        ORDER BY COALESCE(customName, title) ASC, id DESC
        """,
    )
    fun selectBySystems(systemIds: List<String>): PagingSource<Int, Game>

    @Query("SELECT DISTINCT systemId FROM games ORDER BY systemId ASC")
    suspend fun selectSystems(): List<String>

    @Query("SELECT count(*) count, systemId systemId FROM games WHERE $VISIBLE_GAME GROUP BY systemId")
    fun selectSystemsWithCount(): Flow<List<SystemCount>>

    @Insert
    fun insert(games: List<Game>): List<Long>

    @Delete
    fun delete(games: List<Game>)

    @Query("UPDATE games SET systemId = :system, title = :title, developer = NULL, coverFrontUrl = NULL WHERE id = :id")
    fun correctSystem(
        id: Int,
        system: String,
        title: String,
    )

    @Query(
        """
        UPDATE games SET systemId = 'gc', fileName = :fileName, title = :title, developer = NULL, coverFrontUrl = :cover
        WHERE id = :id AND (systemId != 'gc' OR fileName != :fileName)
        """,
    )
    fun correctGameCube(
        id: Int,
        fileName: String,
        title: String,
        cover: String,
    )

    @Query("UPDATE games SET lastPlayedAt = :time WHERE id = :id")
    suspend fun markPlayed(
        id: Int,
        time: Long,
    )

    @Query("UPDATE games SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(
        id: Int,
        favorite: Boolean,
    )

    @Query("UPDATE games SET customName = :name WHERE id = :id")
    suspend fun setCustomName(
        id: Int,
        name: String?,
    )

    @Query("UPDATE games SET customCoverUri = :uri WHERE id = :id")
    suspend fun setCustomCover(
        id: Int,
        uri: String?,
    ): Int
}

data class IndexedGame(
    val id: Int,
    val fileUri: String,
    val systemId: String,
)

data class SystemCount(
    val systemId: String,
    val count: Int,
)
