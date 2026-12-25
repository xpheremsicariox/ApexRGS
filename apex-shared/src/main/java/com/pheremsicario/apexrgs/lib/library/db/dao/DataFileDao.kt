package com.pheremsicario.apexrgs.lib.library.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.pheremsicario.apexrgs.lib.library.db.entity.DataFile

@Dao
interface DataFileDao {
    @Query("SELECT * FROM datafiles where gameId = :gameId")
    fun selectDataFilesForGame(gameId: Int): List<DataFile>

    @Query("SELECT * FROM datafiles WHERE gameId IN (:ids) ORDER BY id")
    fun selectForGames(ids: List<Int>): List<DataFile>

    @Query("DELETE FROM datafiles WHERE gameId IN (:ids)")
    fun deleteForGames(ids: List<Int>)

    @Query("SELECT COUNT(*) FROM datafiles WHERE fileUri = :uri")
    fun countReferences(uri: String): Int

    @Query("SELECT * FROM datafiles WHERE fileUri IN (:uris) AND gameId != :excludingGameId")
    fun selectReferences(
        uris: List<String>,
        excludingGameId: Int,
    ): List<DataFile>

    @Query("SELECT * FROM datafiles WHERE fileUri IN (:uris) AND gameId NOT IN (:excludedGameIds)")
    fun selectReferencesExcludingGames(
        uris: List<String>,
        excludedGameIds: List<Int>,
    ): List<DataFile>

    @Insert
    fun insert(dataFiles: List<DataFile>)
}
