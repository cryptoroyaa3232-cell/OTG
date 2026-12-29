package com.example

import android.app.Application
import com.example.core.AppContainer

class OtgPrintApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    container.usbHostController.start()
  }

  override fun onTerminate() {
    container.usbHostController.stop()
    super.onTerminate()
  }
}
