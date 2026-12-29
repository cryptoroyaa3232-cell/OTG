package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [PrintJobEntity::class, KnownPrinterEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class OtgPrintDatabase : RoomDatabase() {
  abstract fun printJobDao(): PrintJobDao

  abstract fun knownPrinterDao(): KnownPrinterDao

  companion object {
    @Volatile private var INSTANCE: OtgPrintDatabase? = null

    fun getInstance(context: Context): OtgPrintDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                OtgPrintDatabase::class.java,
                "otg_print.db",
              )
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
