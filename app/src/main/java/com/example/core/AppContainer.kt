package com.example.core

import android.content.Context
import com.example.data.AppPreferences
import com.example.data.OtgPrintRepository
import com.example.database.OtgPrintDatabase
import com.example.hardware.UsbHostController
import com.example.printing.PrintEngine
import com.example.rendering.DocumentRenderer

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val database: OtgPrintDatabase = OtgPrintDatabase.getInstance(appContext)
  val repository: OtgPrintRepository =
    OtgPrintRepository(
      printJobDao = database.printJobDao(),
      knownPrinterDao = database.knownPrinterDao(),
    )
  val preferences: AppPreferences = AppPreferences(appContext)
  val usbHostController: UsbHostController = UsbHostController(appContext)
  val documentRenderer: DocumentRenderer = DocumentRenderer(appContext)
  val printEngine: PrintEngine =
    PrintEngine(
      usbHostController = usbHostController,
      documentRenderer = documentRenderer,
      repository = repository,
    )
}
