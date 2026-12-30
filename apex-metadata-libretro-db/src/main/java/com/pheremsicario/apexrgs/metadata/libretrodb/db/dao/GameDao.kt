package com.pheremsicario.apexrgs.metadata.libretrodb.db.dao

import androidx.room.Dao
import androidx.room.Query
import com.pheremsicario.apexrgs.metadata.libretrodb.db.entity.LibretroRom

@Dao
interface GameDao {
    @Query("SELECT * FROM games WHERE system NOT IN ('nds', '3ds') AND romName LIKE :romName")
    suspend fun findByName(romName: String): List<LibretroRom>?

    @Query("SELECT * FROM games WHERE system NOT IN ('nds', '3ds') AND romName = :romName LIMIT 1")
    suspend fun findByFileName(romName: String): LibretroRom?

    @Query("SELECT * FROM games WHERE system NOT IN ('nds', '3ds') AND crc32 = :crc LIMIT 1")
    suspend fun findByCRC(crc: String): LibretroRom?

    @Query("SELECT * FROM games WHERE system NOT IN ('nds', '3ds') AND serial = :serial LIMIT 1")
    suspend fun findBySerial(serial: String): LibretroRom?
}
