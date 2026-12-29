package com.example.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PrintJobDao {
  @Query("SELECT * FROM print_jobs ORDER BY timestampMillis DESC LIMIT 100")
  fun observeRecentJobs(): Flow<List<PrintJobEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertJob(job: PrintJobEntity): Long

  @Query("DELETE FROM print_jobs WHERE id = :id")
  suspend fun deleteJobById(id: Long)

  @Query("DELETE FROM print_jobs")
  suspend fun clearAllJobs()
}

@Dao
interface KnownPrinterDao {
  @Query("SELECT * FROM known_printers ORDER BY lastSeenMillis DESC")
  fun observeAllPrinters(): Flow<List<KnownPrinterEntity>>

  @Query("SELECT * FROM known_printers WHERE vidPid = :vidPid LIMIT 1")
  suspend fun getPrinter(vidPid: String): KnownPrinterEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPrinter(printer: KnownPrinterEntity)

  @Query("UPDATE known_printers SET preferredPaperId = :paperId WHERE vidPid = :vidPid")
  suspend fun updatePreferredPaper(vidPid: String, paperId: String)

  @Query("DELETE FROM known_printers WHERE vidPid = :vidPid")
  suspend fun deletePrinter(vidPid: String)
}
