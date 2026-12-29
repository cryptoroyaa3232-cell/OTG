package com.example

import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppStringsProvider
import com.example.core.ThemeMode
import com.example.domain.AppScreen
import com.example.presentation.DevicesScreen
import com.example.presentation.DockItem
import com.example.presentation.DotMatrixBackdrop
import com.example.presentation.FilePickerScreen
import com.example.presentation.FilePreviewSwitcher
import com.example.presentation.FloatingPillDock
import com.example.presentation.HomeScreen
import com.example.presentation.OtgPrintViewModel
import com.example.presentation.PreviewScreen
import com.example.presentation.PrintSettingsScreen
import com.example.presentation.PrintStatusScreen
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.OtgPrintTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val viewModel: OtgPrintViewModel by viewModels {
    OtgPrintViewModel.Factory((application as OtgPrintApplication).container)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handleUsbAttachIntent(intent)

    setContent {
      val language by viewModel.language.collectAsStateWithLifecycle()
      val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
      val isDark =
        when (themeMode) {
          ThemeMode.SYSTEM -> isSystemInDarkTheme()
          ThemeMode.LIGHT -> false
          ThemeMode.DARK -> true
        }
      val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
      val strings = AppStringsProvider.forLanguage(language)

      val documentPicker =
        rememberLauncherForActivityResult(
          contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
          if (uri != null) {
            runCatching {
              contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
              )
            }
            viewModel.onDocumentPicked(uri)
          }
        }

      OtgPrintTheme(darkTheme = isDark) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
          OtgPrintAppShell(
            viewModel = viewModel,
            strings = strings,
            onLaunchDocumentPicker = {
              documentPicker.launch(
                arrayOf(
                  "application/pdf",
                  "image/jpeg",
                  "image/png",
                  "text/plain",
                )
              )
            },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handleUsbAttachIntent(intent)
  }

  private fun handleUsbAttachIntent(intent: Intent?) {
    if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
      viewModel.refreshUsbDevices()
      viewModel.navigateTo(AppScreen.DEVICES)
    }
  }
}

private fun pageIndexForScreen(screen: AppScreen): Int =
  when (screen) {
    AppScreen.HOME -> 0
    AppScreen.DEVICES -> 1
    AppScreen.FILE_PICKER, AppScreen.PREVIEW -> 2
    AppScreen.SETTINGS -> 3
    AppScreen.STATUS -> 4
  }

@Composable
private fun OtgPrintAppShell(
  viewModel: OtgPrintViewModel,
  strings: com.example.core.AppStrings,
  onLaunchDocumentPicker: () -> Unit,
) {
  val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
  val language by viewModel.language.collectAsStateWithLifecycle()
  val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
  val attachedDevices by viewModel.attachedDevices.collectAsStateWithLifecycle()
  val selectedDeviceName by viewModel.selectedDeviceName.collectAsStateWithLifecycle()
  val selectedDocument by viewModel.selectedDocument.collectAsStateWithLifecycle()
  val fileError by viewModel.fileError.collectAsStateWithLifecycle()
  val printConfig by viewModel.printConfig.collectAsStateWithLifecycle()
  val previewState by viewModel.previewState.collectAsStateWithLifecycle()
  val thermalPreview by viewModel.thermalPreview.collectAsStateWithLifecycle()
  val printProgress by viewModel.printProgress.collectAsStateWithLifecycle()
  val recentJobs by viewModel.recentJobs.collectAsStateWithLifecycle()
  val knownPrinters by viewModel.knownPrinters.collectAsStateWithLifecycle()
  val usbNotice by viewModel.usbNotice.collectAsStateWithLifecycle()
  val haptics = LocalHapticFeedback.current
  val statusColors = LocalStatusColors.current
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = rememberCoroutineScope()
  val activePreviewBitmap =
    if (thermalPreview && previewState.thermalBitmap != null) previewState.thermalBitmap
    else previewState.bitmap

  val activeDevice = attachedDevices.firstOrNull { it.systemDeviceName == selectedDeviceName }
  val isPrinterReady =
    activeDevice != null && activeDevice.isCompatible && activeDevice.hasPermission

  // Remember which sub-view of tab 2 (File Picker vs Preview) was last active
  var lastFileSubScreen by remember { mutableStateOf(AppScreen.FILE_PICKER) }
  var isPreviewZoomed by remember { mutableStateOf(false) }

  LaunchedEffect(currentScreen) {
    if (currentScreen == AppScreen.FILE_PICKER || currentScreen == AppScreen.PREVIEW) {
      lastFileSubScreen = currentScreen
    }
  }

  val activeDockScreen =
    if (currentScreen == AppScreen.PREVIEW) AppScreen.FILE_PICKER else currentScreen
  val targetPage = pageIndexForScreen(currentScreen)
  val pagerState = rememberPagerState(initialPage = targetPage, pageCount = { 5 })

  val latestScreen by androidx.compose.runtime.rememberUpdatedState(currentScreen)
  val latestFileSubScreen by androidx.compose.runtime.rememberUpdatedState(lastFileSubScreen)

  // Keep HorizontalPager synced when ViewModel/buttons/dock change currentScreen
  LaunchedEffect(targetPage) {
    if (pagerState.currentPage != targetPage) {
      pagerState.animateScrollToPage(
        page = targetPage,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
      )
    }
  }

  // Sync manual user swipes back into ViewModel.currentScreen without feedback loops
  LaunchedEffect(pagerState) {
    var firstEmission = true
    snapshotFlow { pagerState.settledPage }
      .distinctUntilChanged()
      .collect { settled ->
        if (firstEmission) {
          firstEmission = false
          return@collect
        }
        val expectedForCurrent = pageIndexForScreen(latestScreen)
        if (settled != expectedForCurrent) {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          val destination =
            when (settled) {
              0 -> AppScreen.HOME
              1 -> AppScreen.DEVICES
              2 -> latestFileSubScreen
              3 -> AppScreen.SETTINGS
              else -> AppScreen.STATUS
            }
          viewModel.navigateTo(destination)
        }
      }
  }

  BackHandler(enabled = currentScreen != AppScreen.HOME) {
    if (currentScreen == AppScreen.PREVIEW) {
      viewModel.navigateTo(AppScreen.FILE_PICKER)
    } else {
      viewModel.navigateTo(AppScreen.HOME)
    }
  }

  val dockItems =
    listOf(
      DockItem(AppScreen.HOME, strings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
      DockItem(
        AppScreen.DEVICES,
        strings.navDevices,
        Icons.Filled.Usb,
        Icons.Outlined.Usb,
        "nav_devices",
        showLiveDot = isPrinterReady,
      ),
      DockItem(AppScreen.FILE_PICKER, strings.navFile, Icons.Filled.FolderOpen, Icons.Outlined.FolderOpen, "nav_file"),
      DockItem(AppScreen.SETTINGS, strings.navSettings, Icons.Filled.Tune, Icons.Outlined.Tune, "nav_settings"),
      DockItem(
        AppScreen.STATUS,
        strings.navStatus,
        Icons.Filled.Print,
        Icons.Outlined.Print,
        "nav_status",
        showLiveDot = printProgress.isRunning,
      ),
    )

  val onSelectDockTab: (AppScreen) -> Unit = { screen ->
    val destination = if (screen == AppScreen.FILE_PICKER) lastFileSubScreen else screen
    viewModel.navigateTo(destination)
  }

  // Lock horizontal tab swipe strictly when the user is zoomed into a Preview document
  val allowHorizontalSwipe =
    !(pagerState.currentPage == 2 && lastFileSubScreen == AppScreen.PREVIEW && isPreviewZoomed)

  DotMatrixBackdrop {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 680.dp

      Row(modifier = Modifier.fillMaxSize()) {
        if (useRail) {
          NavigationRail(
            containerColor = statusColors.dockSurface,
            modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing),
          ) {
            dockItems.forEach { item ->
              val selected = activeDockScreen == item.screen
              NavigationRailItem(
                selected = selected,
                onClick = {
                  if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onSelectDockTab(item.screen)
                },
                modifier = Modifier.testTag(item.testTag),
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                  )
                },
                label = { Text(item.label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
          ) {
            HorizontalPager(
              state = pagerState,
              beyondViewportPageCount = 1,
              userScrollEnabled = allowHorizontalSwipe,
              modifier = Modifier.widthIn(max = 780.dp).fillMaxSize(),
            ) { page ->
              when (page) {
                0 ->
                  HomeScreen(
                    strings = strings,
                    language = language,
                    themeMode = themeMode,
                    isUsbHostSupported = viewModel.isUsbHostSupported,
                    activeDevice = activeDevice,
                    selectedDocument = selectedDocument,
                    recentJobs = recentJobs,
                    onNavigate = viewModel::navigateTo,
                    onToggleLanguage = viewModel::toggleLanguage,
                    onSetThemeMode = viewModel::setThemeMode,
                    onDeleteJob = viewModel::deleteHistoryJob,
                    onClearHistory = viewModel::clearHistory,
                  )
                1 ->
                  DevicesScreen(
                    strings = strings,
                    language = language,
                    isUsbHostSupported = viewModel.isUsbHostSupported,
                    attachedDevices = attachedDevices,
                    selectedDeviceName = selectedDeviceName,
                    knownPrinters = knownPrinters,
                    usbNotice = usbNotice,
                    onRefresh = viewModel::refreshUsbDevices,
                    onSelectDevice = viewModel::selectDevice,
                    onRequestPermission = viewModel::requestUsbPermission,
                    onDeleteProfile = viewModel::deletePrinterProfile,
                  )
                2 -> {
                  val showPreview = lastFileSubScreen == AppScreen.PREVIEW
                  Column(modifier = Modifier.fillMaxSize()) {
                    if (selectedDocument != null || showPreview) {
                      FilePreviewSwitcher(
                        showPreview = showPreview,
                        fileLabel = strings.navFile,
                        previewLabel = strings.navPreview,
                        onSelectFile = {
                          lastFileSubScreen = AppScreen.FILE_PICKER
                          viewModel.navigateTo(AppScreen.FILE_PICKER)
                        },
                        onSelectPreview = {
                          lastFileSubScreen = AppScreen.PREVIEW
                          viewModel.navigateTo(AppScreen.PREVIEW)
                        },
                      )
                    }
                    AnimatedContent(
                      targetState = showPreview,
                      transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                      label = "file_preview_subscreen",
                      modifier = Modifier.weight(1f),
                    ) { isPreview ->
                      if (isPreview) {
                        PreviewScreen(
                          strings = strings,
                          document = selectedDocument,
                          previewState = previewState,
                          onChangePage = viewModel::loadPreviewPage,
                          onNavigate = viewModel::navigateTo,
                          onZoomChanged = { zoomed -> isPreviewZoomed = zoomed },
                          pageEdit = printConfig.pageEdit,
                          onUpdatePageEdit = viewModel::updatePageEdit,
                          onRotate90 = viewModel::rotatePage90,
                          onResetPageEdits = viewModel::resetPageEdits,
                          thermalPreview = thermalPreview,
                          onToggleThermalPreview = viewModel::toggleThermalPreview,
                          onApplyPreset = viewModel::applyPageEditPreset,
                          onSharePage = { bmp ->
                            com.example.rendering.TestPageGenerator.shareBitmap(
                              context = context,
                              bitmap = bmp,
                              title = selectedDocument?.displayName ?: strings.appName,
                            )
                          },
                          onRequestThumbnail = viewModel::requestThumbnail,
                          onLoadCropBase = viewModel::loadCropBasePage,
                        )
                      } else {
                        FilePickerScreen(
                          strings = strings,
                          language = language,
                          selectedDocument = selectedDocument,
                          fileError = fileError,
                          onLaunchPicker = onLaunchDocumentPicker,
                          onClearDocument = viewModel::clearSelectedDocument,
                          onNavigate = viewModel::navigateTo,
                          onGenerateTestPage = {
                            lastFileSubScreen = AppScreen.PREVIEW
                            viewModel.generateAndLoadTestPage(context)
                          },
                        )
                      }
                    }
                  }
                }
                3 ->
                  PrintSettingsScreen(
                    strings = strings,
                    language = language,
                    config = printConfig,
                    document = selectedDocument,
                    activeDevice = activeDevice,
                    pageValidation = viewModel.validatePageRange(),
                    onUpdateCopies = viewModel::updateCopies,
                    onUpdatePrintAll = viewModel::updatePrintAllPages,
                    onUpdateCustomRange = viewModel::updateCustomPageRange,
                    onUpdatePaperSize = viewModel::updatePaperSize,
                    onUpdateDpi = viewModel::updateDpi,
                    onUpdateDither = viewModel::updateDitherMode,
                    onUpdateDriver = viewModel::updateDriverPreference,
                    onUpdateFeedLines = viewModel::updateFeedLines,
                    onUpdateAutoCut = viewModel::updateAutoCut,
                    onStartPrint = viewModel::startPrintJob,
                    onUpdatePageEdit = viewModel::updatePageEdit,
                    onRotate90 = viewModel::rotatePage90,
                    onResetPageEdits = viewModel::resetPageEdits,
                    previewBitmap = activePreviewBitmap,
                    thermalPreview = thermalPreview,
                    onToggleThermalPreview = viewModel::toggleThermalPreview,
                    onApplyPreset = viewModel::applyPageEditPreset,
                  )
                else ->
                  PrintStatusScreen(
                    strings = strings,
                    language = language,
                    progress = printProgress,
                    canRetry = selectedDocument != null && activeDevice != null,
                    onCancel = viewModel::cancelPrintJob,
                    onRetry = viewModel::startPrintJob,
                    previewBitmap = activePreviewBitmap,
                    printerLabel = activeDevice?.productName?.takeIf { it.isNotBlank() } ?: activeDevice?.vidPidKey,
                    activeDevice = activeDevice,
                    onOpenDevices = { viewModel.navigateTo(AppScreen.DEVICES) },
                    onRequestPermission = { device -> viewModel.requestUsbPermission(device.systemDeviceName) },
                  )
              }
            }
          }

          if (!useRail) {
            FloatingPillDock(
              items = dockItems,
              currentScreen = activeDockScreen,
              onSelect = onSelectDockTab,
              modifier = Modifier.align(Alignment.BottomCenter),
            )
          }
        }
      }
    }
  }
}
