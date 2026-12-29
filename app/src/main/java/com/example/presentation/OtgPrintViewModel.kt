package com.example.presentation

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.core.AppLanguage
import com.example.core.ThemeMode
import com.example.domain.AppScreen
import com.example.domain.DitherMode
import com.example.domain.DriverId
import com.example.domain.KnownPrinterProfile
import com.example.domain.PageRangeParser
import com.example.domain.PaperSize
import com.example.domain.PrintConfig
import com.example.domain.PrintHistoryItem
import com.example.domain.PrintJobProgress
import com.example.domain.SelectedDocument
import com.example.domain.UsbDeviceInfo
import com.example.hardware.UsbEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PreviewState(
  val pageIndex: Int = 0,
  val bitmap: Bitmap? = null,
  val thermalBitmap: Bitmap? = null,
  val cropBaseBitmap: Bitmap? = null,
  val thumbnails: Map<Int, Bitmap> = emptyMap(),
  val isLoading: Boolean = false,
  val isCropBaseLoading: Boolean = false,
  val errorMessage: String? = null,
)

class OtgPrintViewModel(private val container: AppContainer) : ViewModel() {
  private val usbController = container.usbHostController
  private val repository = container.repository
  private val documentRenderer = container.documentRenderer
  private val printEngine = container.printEngine
  private val preferences = container.preferences

  val isUsbHostSupported: Boolean = usbController.isUsbHostSupported

  val language: StateFlow<AppLanguage> =
    preferences.language.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = AppLanguage.PERSIAN,
    )

  val themeMode: StateFlow<ThemeMode> =
    preferences.themeMode.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = ThemeMode.SYSTEM,
    )

  val attachedDevices: StateFlow<List<UsbDeviceInfo>> = usbController.attachedDevices

  val recentJobs: StateFlow<List<PrintHistoryItem>> =
    repository.recentJobs.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  val knownPrinters: StateFlow<List<KnownPrinterProfile>> =
    repository.knownPrinters.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  private val _currentScreen = MutableStateFlow(AppScreen.HOME)
  val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

  private val _selectedDeviceName = MutableStateFlow<String?>(null)
  val selectedDeviceName: StateFlow<String?> = _selectedDeviceName.asStateFlow()

  private val _selectedDocument = MutableStateFlow<SelectedDocument?>(null)
  val selectedDocument: StateFlow<SelectedDocument?> = _selectedDocument.asStateFlow()

  private val _fileError = MutableStateFlow<String?>(null)
  val fileError: StateFlow<String?> = _fileError.asStateFlow()

  private val _printConfig = MutableStateFlow(PrintConfig())
  val printConfig: StateFlow<PrintConfig> = _printConfig.asStateFlow()

  private val _previewState = MutableStateFlow(PreviewState())
  val previewState: StateFlow<PreviewState> = _previewState.asStateFlow()

  private val _thermalPreview = MutableStateFlow(false)
  val thermalPreview: StateFlow<Boolean> = _thermalPreview.asStateFlow()

  private val _printProgress = MutableStateFlow(PrintJobProgress())
  val printProgress: StateFlow<PrintJobProgress> = _printProgress.asStateFlow()

  private val _usbNotice = MutableStateFlow<String?>(null)
  val usbNotice: StateFlow<String?> = _usbNotice.asStateFlow()

  private var activePrintJob: Job? = null
  private var previewJob: Job? = null
  private var thermalJob: Job? = null
  private var cropBaseJob: Job? = null
  private var recountJob: Job? = null
  private var documentInspectJob: Job? = null
  private val thumbnailJobs = mutableMapOf<Int, Job>()

  init {
    viewModelScope.launch {
      usbController.attachedDevices.collect { devices ->
        // Persist newly detected real devices into Room once per emission
        devices.forEach { device ->
          launch(Dispatchers.IO) { repository.saveOrUpdateAttachedDevice(device) }
        }
        val current = _selectedDeviceName.value
        if (current == null || devices.none { it.systemDeviceName == current }) {
          val preferred = devices.firstOrNull { it.isCompatible } ?: devices.firstOrNull()
          _selectedDeviceName.value = preferred?.systemDeviceName
          if (preferred != null) {
            val savedPaper = repository.getPreferredPaper(preferred.vidPidKey)
            if (savedPaper != null) {
              _printConfig.update { it.copy(paperSize = savedPaper) }
            }
          }
        }
      }
    }

    viewModelScope.launch {
      usbController.events.collect { event ->
        when (event) {
          is UsbEvent.DeviceAttached -> {
            if (_selectedDeviceName.value == null) {
              _selectedDeviceName.value = event.device.systemDeviceName
            }
          }
          is UsbEvent.DeviceDetached -> {
            if (_selectedDeviceName.value == event.systemDeviceName) {
              _selectedDeviceName.value = null
            }
            if (_printProgress.value.isRunning) {
              activePrintJob?.cancel()
            }
          }
          is UsbEvent.PermissionResult -> {
            _usbNotice.value =
              if (event.granted) null
              else {
                if (language.value == AppLanguage.PERSIAN) {
                  "مجوز دسترسی USB برای ${event.device.displayName} (${event.device.vidPidKey}) رد شد."
                } else {
                  "USB permission denied for ${event.device.displayName} (${event.device.vidPidKey})."
                }
              }
          }
        }
      }
    }
  }

  fun navigateTo(screen: AppScreen) {
    _currentScreen.value = screen
    if (screen == AppScreen.PREVIEW && _selectedDocument.value != null && _previewState.value.bitmap == null) {
      loadPreviewPage(_previewState.value.pageIndex)
    }
  }

  fun toggleLanguage() {
    val next = if (language.value == AppLanguage.PERSIAN) AppLanguage.ENGLISH else AppLanguage.PERSIAN
    viewModelScope.launch { preferences.setLanguage(next) }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { preferences.setThemeMode(mode) }
  }

  fun refreshUsbDevices() {
    _usbNotice.value = null
    usbController.refreshDevices()
  }

  fun selectDevice(systemDeviceName: String) {
    _selectedDeviceName.value = systemDeviceName
    val dev = attachedDevices.value.firstOrNull { it.systemDeviceName == systemDeviceName }
    if (dev != null) {
      viewModelScope.launch {
        val savedPaper = repository.getPreferredPaper(dev.vidPidKey)
        if (savedPaper != null) {
          updatePaperSize(savedPaper)
        }
      }
    }
  }

  fun requestUsbPermission(systemDeviceName: String) {
    _usbNotice.value = null
    val ok = usbController.requestPermission(systemDeviceName)
    if (!ok) {
      _usbNotice.value =
        if (language.value == AppLanguage.PERSIAN) {
          "امکان درخواست مجوز USB برای دستگاه انتخاب‌شده وجود ندارد."
        } else {
          "Could not request USB permission for selected device."
        }
    }
  }

  fun onDocumentPicked(uri: Uri) {
    _fileError.value = null
    documentInspectJob?.cancel()
    previewJob?.cancel()
    recountJob?.cancel()
    documentInspectJob =
      viewModelScope.launch(Dispatchers.IO) {
        val cfg = _printConfig.value
        val result = documentRenderer.inspectDocument(uri, cfg.paperSize, cfg.dpi)
        if (!isActive) return@launch
        result
          .onSuccess { doc ->
            _selectedDocument.value = doc
            _printConfig.update { it.copy(printAllPages = true, customPageRange = "") }
            thumbnailJobs.values.forEach { it.cancel() }
            thumbnailJobs.clear()
            cropBaseJob?.cancel()
            // Drop reference safely instead of calling recycle() while Compose may draw the frame
            _previewState.value = PreviewState(pageIndex = 0, bitmap = null, isLoading = false)
            loadPreviewPage(0)
          }
          .onFailure { err ->
            _fileError.value = err.message ?: if (language.value == AppLanguage.PERSIAN) "خواندن فایل ناموفق بود" else "Failed to read file"
          }
      }
  }

  fun clearSelectedDocument() {
    documentInspectJob?.cancel()
    previewJob?.cancel()
    thermalJob?.cancel()
    cropBaseJob?.cancel()
    recountJob?.cancel()
    thumbnailJobs.values.forEach { it.cancel() }
    thumbnailJobs.clear()
    // Never synchronously recycle() a Bitmap still held by Compose State (prevents "recycled bitmap" crash)
    _selectedDocument.value = null
    _previewState.value = PreviewState()
    _fileError.value = null
    viewModelScope.launch(Dispatchers.IO) { documentRenderer.clearActiveCache() }
  }

  fun loadPreviewPage(pageIndex: Int) {
    val doc = _selectedDocument.value ?: return
    val clamped = pageIndex.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
    previewJob?.cancel()
    previewJob =
      viewModelScope.launch(Dispatchers.IO) {
        _previewState.update {
          it.copy(
            pageIndex = clamped,
            cropBaseBitmap = if (it.pageIndex != clamped) null else it.cropBaseBitmap,
            isLoading = true,
            errorMessage = null,
          )
        }
        val cfg = _printConfig.value
        val result =
          documentRenderer.renderPage(
            document = doc,
            pageIndex = clamped,
            paperSize = cfg.paperSize,
            dpi = cfg.dpi,
            maxWidthPx = 900,
            editOptions = cfg.pageEdit,
          )
        if (!isActive) return@launch
        result
          .onSuccess { bmp ->
            val thermal =
              if (_thermalPreview.value) {
                com.example.rendering.MonochromeDitherer.renderThermalPreview(
                  source = bmp,
                  mode = cfg.ditherMode,
                  threshold = cfg.pageEdit.ditherThreshold,
                )
              } else {
                null
              }
            if (!isActive) return@launch
            _previewState.update {
              it.copy(
                pageIndex = clamped,
                bitmap = bmp,
                thermalBitmap = thermal,
                isLoading = false,
                errorMessage = null,
              )
            }
          }
          .onFailure { err ->
            _previewState.update {
              it.copy(
                pageIndex = clamped,
                isLoading = false,
                errorMessage = err.message ?: "Render error",
              )
            }
          }
      }
  }

  fun toggleThermalPreview() {
    val next = !_thermalPreview.value
    _thermalPreview.value = next
    refreshThermalPreviewIfNeeded()
  }

  private fun refreshThermalPreviewIfNeeded() {
    thermalJob?.cancel()
    if (!_thermalPreview.value) {
      _previewState.update { it.copy(thermalBitmap = null) }
      return
    }
    val bmp = _previewState.value.bitmap ?: return
    val cfg = _printConfig.value
    thermalJob =
      viewModelScope.launch(Dispatchers.IO) {
        val thermal =
          com.example.rendering.MonochromeDitherer.renderThermalPreview(
            source = bmp,
            mode = cfg.ditherMode,
            threshold = cfg.pageEdit.ditherThreshold,
          )
        if (!isActive) return@launch
        _previewState.update { it.copy(thermalBitmap = thermal) }
      }
  }

  /** Renders an uncropped page frame for the interactive Crop Mode overlay. */
  fun loadCropBasePage() {
    val doc = _selectedDocument.value ?: return
    val pageIdx = _previewState.value.pageIndex
    val cfg = _printConfig.value
    cropBaseJob?.cancel()
    cropBaseJob =
      viewModelScope.launch(Dispatchers.IO) {
        _previewState.update { it.copy(isCropBaseLoading = true) }
        val result =
          documentRenderer.renderPage(
            document = doc,
            pageIndex = pageIdx,
            paperSize = cfg.paperSize,
            dpi = cfg.dpi,
            maxWidthPx = 900,
            editOptions = com.example.domain.PageEditOptions.Default,
          )
        if (!isActive) return@launch
        _previewState.update {
          it.copy(
            cropBaseBitmap = result.getOrNull(),
            isCropBaseLoading = false,
          )
        }
      }
  }

  /** Lazily renders a bounded low-resolution thumbnail for multi-page strip navigation. */
  fun requestThumbnail(pageIndex: Int) {
    val doc = _selectedDocument.value ?: return
    if (doc.pageCount <= 1 || pageIndex !in 0 until doc.pageCount) return
    if (_previewState.value.thumbnails.containsKey(pageIndex)) return
    if (thumbnailJobs[pageIndex]?.isActive == true) return
    val cfg = _printConfig.value
    thumbnailJobs[pageIndex] =
      viewModelScope.launch(Dispatchers.IO) {
        val res =
          documentRenderer.renderThumbnail(
            document = doc,
            pageIndex = pageIndex,
            paperSize = cfg.paperSize,
            dpi = cfg.dpi,
            thumbWidthPx = 128,
          )
        if (!isActive) return@launch
        val bmp = res.getOrNull() ?: return@launch
        _previewState.update { state ->
          if (state.thumbnails.containsKey(pageIndex)) state
          else {
            val updated = state.thumbnails.toMutableMap()
            // Cap in-memory thumbnails safely at 30 entries to avoid unbounded RAM growth
            if (updated.size >= 30) {
              val oldestKey = updated.keys.firstOrNull { it != state.pageIndex }
              if (oldestKey != null) updated.remove(oldestKey)
            }
            updated[pageIndex] = bmp
            state.copy(thumbnails = updated)
          }
        }
      }
  }

  fun updateCopies(copies: Int) {
    _printConfig.update { it.copy(copies = copies.coerceIn(1, 99)) }
  }

  fun updatePrintAllPages(all: Boolean) {
    _printConfig.update { it.copy(printAllPages = all) }
  }

  fun updateCustomPageRange(range: String) {
    _printConfig.update { it.copy(customPageRange = range, printAllPages = false) }
  }

  fun updatePaperSize(paperSize: PaperSize) {
    _printConfig.update { it.copy(paperSize = paperSize) }
    val dev = getSelectedDevice()
    if (dev != null) {
      viewModelScope.launch { repository.updatePreferredPaper(dev.vidPidKey, paperSize) }
    }
    scheduleRecountAndPreview(paperSize, _printConfig.value.dpi)
  }

  fun updateDpi(dpi: Int) {
    val safeDpi = if (dpi == 300) 300 else 203
    _printConfig.update { it.copy(dpi = safeDpi) }
    scheduleRecountAndPreview(_printConfig.value.paperSize, safeDpi)
  }

  private fun scheduleRecountAndPreview(paperSize: PaperSize, dpi: Int) {
    val doc = _selectedDocument.value ?: return
    recountJob?.cancel()
    recountJob =
      viewModelScope.launch(Dispatchers.IO) {
        val recounted = documentRenderer.recountPagesForPaper(doc, paperSize, dpi)
        if (!isActive) return@launch
        if (recounted != doc.pageCount) {
          _selectedDocument.value = doc.copy(pageCount = recounted)
        }
        val safeIdx = _previewState.value.pageIndex.coerceIn(0, (recounted - 1).coerceAtLeast(0))
        loadPreviewPage(safeIdx)
      }
  }

  fun updateDitherMode(mode: DitherMode) {
    _printConfig.update { it.copy(ditherMode = mode) }
    if (_thermalPreview.value) {
      refreshThermalPreviewIfNeeded()
    }
  }

  fun updateDriverPreference(driverId: DriverId) {
    _printConfig.update { it.copy(driverPreference = driverId) }
  }

  fun updateFeedLines(lines: Int) {
    _printConfig.update { it.copy(feedLines = lines.coerceIn(0, 12)) }
  }

  fun updateAutoCut(autoCut: Boolean) {
    _printConfig.update { it.copy(autoCut = autoCut) }
  }

  private var editPreviewDebounceJob: Job? = null

  fun updatePageEdit(
    debounce: Boolean = false,
    transform: (com.example.domain.PageEditOptions) -> com.example.domain.PageEditOptions,
  ) {
    _printConfig.update { it.copy(pageEdit = transform(it.pageEdit)) }
    if (_selectedDocument.value == null) return
    editPreviewDebounceJob?.cancel()
    if (!debounce) {
      loadPreviewPage(_previewState.value.pageIndex)
    } else {
      editPreviewDebounceJob =
        viewModelScope.launch {
          kotlinx.coroutines.delay(140L)
          loadPreviewPage(_previewState.value.pageIndex)
        }
    }
  }

  fun rotatePage90() {
    updatePageEdit { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
  }

  fun applyPageEditPreset(preset: com.example.domain.PageEditOptions) {
    updatePageEdit(debounce = false) { current ->
      if (preset == com.example.domain.PageEditOptions.Default) {
        preset
      } else {
        preset.copy(headerText = current.headerText)
      }
    }
  }

  fun resetPageEdits() {
    updatePageEdit { com.example.domain.PageEditOptions.Default }
  }

  fun generateAndLoadTestPage(context: android.content.Context) {
    _fileError.value = null
    val appContext = context.applicationContext
    documentInspectJob?.cancel()
    previewJob?.cancel()
    thermalJob?.cancel()
    recountJob?.cancel()
    documentInspectJob =
      viewModelScope.launch(Dispatchers.IO) {
        val cfg = _printConfig.value
        val uriResult =
          runCatching {
            val file =
              com.example.rendering.TestPageGenerator.generateTestPageFile(
                context = appContext,
                paperSize = cfg.paperSize,
                dpi = cfg.dpi,
              )
            Uri.fromFile(file)
          }
        if (!isActive) return@launch
        uriResult
          .onSuccess { uri ->
            val inspectResult = documentRenderer.inspectDocument(uri, cfg.paperSize, cfg.dpi)
            if (!isActive) return@launch
            inspectResult
              .onSuccess { doc ->
                _selectedDocument.value = doc
                _printConfig.update { it.copy(printAllPages = true, customPageRange = "") }
                _previewState.value = PreviewState(pageIndex = 0, bitmap = null, isLoading = false)
                _currentScreen.value = AppScreen.PREVIEW
                loadPreviewPage(0)
              }
              .onFailure { err ->
                _fileError.value = err.message ?: "Failed to load test page"
              }
          }
          .onFailure { err ->
            _fileError.value = err.message ?: "Failed to generate test page"
          }
      }
  }

  fun getSelectedDevice(): UsbDeviceInfo? {
    val target = _selectedDeviceName.value ?: return null
    return attachedDevices.value.firstOrNull { it.systemDeviceName == target }
  }

  fun validatePageRange(): PageRangeParser.ParseResult? {
    val doc = _selectedDocument.value ?: return null
    val cfg = _printConfig.value
    return PageRangeParser.parse(cfg.customPageRange, doc.pageCount, cfg.printAllPages)
  }

  fun startPrintJob() {
    val device = getSelectedDevice() ?: return
    val doc = _selectedDocument.value ?: return
    val config = _printConfig.value
    if (_printProgress.value.isRunning) return

    _currentScreen.value = AppScreen.STATUS
    activePrintJob =
      viewModelScope.launch {
        printEngine.executeJob(
          device = device,
          document = doc,
          config = config,
          onProgress = { progress -> _printProgress.value = progress },
        )
      }
  }

  fun cancelPrintJob() {
    activePrintJob?.cancel()
  }

  fun deleteHistoryJob(id: Long) {
    viewModelScope.launch { repository.deleteJob(id) }
  }

  fun clearHistory() {
    viewModelScope.launch { repository.clearAllJobs() }
  }

  fun deletePrinterProfile(vidPid: String) {
    viewModelScope.launch { repository.deletePrinterProfile(vidPid) }
  }

  override fun onCleared() {
    documentInspectJob?.cancel()
    previewJob?.cancel()
    thermalJob?.cancel()
    recountJob?.cancel()
    editPreviewDebounceJob?.cancel()
    activePrintJob?.cancel()
    super.onCleared()
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return OtgPrintViewModel(container) as T
    }
  }
}
