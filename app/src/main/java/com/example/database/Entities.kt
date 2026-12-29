package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "print_jobs")
data class PrintJobEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val documentName: String,
  val documentType: String,
  val printerName: String,
  val vidPid: String,
  val driverUsed: String,
  val paperSizeId: String,
  val dpi: Int,
  val copies: Int,
  val pagesPrinted: Int,
  val bytesSent: Long,
  val outcome: String,
  val errorMessage: String?,
  val timestampMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "known_printers")
data class KnownPrinterEntity(
  @PrimaryKey val vidPid: String,
  val displayName: String,
  val manufacturer: String?,
  val usbClassLabel: String,
  val detectedDriver: String,
  val isCompatible: Boolean,
  val preferredPaperId: String,
  val lastSeenMillis: Long = System.currentTimeMillis(),
)
