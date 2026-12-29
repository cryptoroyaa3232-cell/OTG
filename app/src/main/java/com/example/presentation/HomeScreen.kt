package com.example.presentation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.AppStrings
import com.example.core.ByteFormatters
import com.example.core.ThemeMode
import com.example.domain.AppScreen
import com.example.domain.CompatibilityStatus
import com.example.domain.PaperSize
import com.example.domain.PrintHistoryItem
import com.example.domain.PrintOutcome
import com.example.domain.SelectedDocument
import com.example.domain.UsbDeviceInfo
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
  strings: AppStrings,
  language: AppLanguage,
  themeMode: ThemeMode,
  isUsbHostSupported: Boolean,
  activeDevice: UsbDeviceInfo?,
  selectedDocument: SelectedDocument?,
  recentJobs: List<PrintHistoryItem>,
  onNavigate: (AppScreen) -> Unit,
  onToggleLanguage: () -> Unit,
  onSetThemeMode: (ThemeMode) -> Unit,
  onDeleteJob: (Long) -> Unit,
  onClearHistory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val isPersian = language == AppLanguage.PERSIAN
  var showQuickSettings by remember { mutableStateOf(false) }

  val isPrinterReady =
    activeDevice != null && activeDevice.isCompatible && activeDevice.hasPermission

  val heroBorderColor by
    animateColorAsState(
      targetValue =
        when {
          isPrinterReady -> statusColors.ready.copy(alpha = 0.72f)
          activeDevice != null && !activeDevice.isCompatible -> statusColors.error.copy(alpha = 0.58f)
          activeDevice != null && !activeDevice.hasPermission -> statusColors.warning.copy(alpha = 0.58f)
          else -> if (statusColors.isDark) statusColors.glassSpecular else statusColors.dockBorder
        },
      animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
      label = "hero_border_color",
    )

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 106.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. Minimal Expressive Top Header with Quick Settings Trigger
    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.weight(1f),
        ) {
          Box(
            modifier =
              Modifier.size(42.dp)
                .shadow(
                  elevation = 10.dp,
                  shape = RoundedCornerShape(14.dp),
                  ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                  spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                )
                .clip(RoundedCornerShape(14.dp))
                .background(
                  Brush.linearGradient(
                    listOf(
                      MaterialTheme.colorScheme.primary,
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                    )
                  )
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.Print,
              contentDescription = stringResource(R.string.cd_app_logo),
              tint = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.size(21.dp),
            )
          }
          Column {
            Text(
              text = strings.appName,
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = strings.homeSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          StatusPill(
            text = strings.offlineBadge,
            contentColor = statusColors.info,
            containerColor = statusColors.infoContainer,
            showDot = false,
          )
          // Frosted Quick Appearance & Language Trigger (opens ModalBottomSheet)
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = statusColors.glassElevated,
            border =
              BorderStroke(
                1.dp,
                if (statusColors.isDark) statusColors.glassSpecular else MaterialTheme.colorScheme.outlineVariant,
              ),
          ) {
            IconButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                showQuickSettings = true
              },
              modifier = Modifier.testTag("home_quick_settings_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Palette,
                contentDescription = strings.appearanceTitle,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }

    // 2. Hardware Hero Glass Card with Bespoke Thermal Printer Render
    item {
      val heroShape = RoundedCornerShape(28.dp)
      val heroTitleColor = Color(0xFFF3F8F5)
      val heroSubColor = Color(0xFFB5C4BC)

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .shadow(
              elevation = if (statusColors.isDark) 20.dp else 14.dp,
              shape = heroShape,
              ambientColor =
                if (isPrinterReady) statusColors.ready.copy(alpha = 0.35f)
                else Color.Black.copy(alpha = 0.28f),
              spotColor =
                if (isPrinterReady) statusColors.ready.copy(alpha = 0.42f)
                else Color.Black.copy(alpha = 0.34f),
            )
            .clip(heroShape)
            .background(Color(0xFF0A0E0C))
            .border(
              width = 1.dp,
              brush =
                Brush.verticalGradient(
                  listOf(heroBorderColor, heroBorderColor.copy(alpha = 0.24f))
                ),
              shape = heroShape,
            )
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onNavigate(AppScreen.DEVICES)
            },
      ) {
        // Generated thermal printer & braided USB-C OTG studio art
        HardwareArtwork(
          drawableRes = R.drawable.img_hero_thermal_printer_1798531868557,
          contentDescription = strings.appName,
          contentScale = ContentScale.Crop,
          alpha = 0.9f,
          modifier = Modifier.matchParentSize(),
        )

        // Atmospheric directional dark scrim so text stays crystal clear over the hardware art
        Box(
          modifier =
            Modifier.matchParentSize()
              .background(
                Brush.verticalGradient(
                  colors =
                    listOf(
                      Color(0x99070908),
                      Color(0xCC070908),
                      Color(0xF0070908),
                    )
                )
              )
        )

        // Subtle emerald glow bloom along top edge when printer is truly ready
        if (isPrinterReady) {
          Box(
            modifier =
              Modifier.matchParentSize()
                .background(
                  Brush.verticalGradient(
                    colors =
                      listOf(
                        statusColors.ready.copy(alpha = 0.22f),
                        Color.Transparent,
                      )
                  )
                )
          )
        }

        Column(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (activeDevice == null) {
              StatusPill(
                text = strings.disconnected,
                contentColor = Color(0xFFFBBF24),
                containerColor = Color(0xAA2F2107),
                showDot = true,
                pulseDot = false,
              )
            } else {
              val (badgeText, badgeFg, badgeBg) =
                when {
                  !activeDevice.isCompatible ->
                    Triple(strings.incompatibleDriverTitle, Color(0xFFF87171), Color(0xBB311212))
                  !activeDevice.hasPermission ->
                    Triple(strings.notGranted, Color(0xFFFBBF24), Color(0xBB2F2107))
                  else ->
                    Triple(strings.connected, Color(0xFF4ADE80), Color(0xBB0B2917))
                }
              StatusPill(
                text = badgeText,
                contentColor = badgeFg,
                containerColor = badgeBg,
                showDot = true,
                pulseDot = isPrinterReady,
              )
            }
          }

          if (!isUsbHostSupported) {
            InfoBanner(
              text = strings.usbHostUnsupported,
              containerColor = Color(0xCC311212),
              contentColor = Color(0xFFFCA5A5),
            )
          }

          Spacer(Modifier.height(14.dp))

          if (activeDevice == null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = strings.noPrinterConnected,
                style = MaterialTheme.typography.headlineSmall,
                color = heroTitleColor,
              )
              Text(
                text = strings.noPrinterConnectedHint,
                style = MaterialTheme.typography.bodySmall,
                color = heroSubColor,
              )
            }
          } else {
            val driverLabel =
              when (activeDevice.compatibility) {
                CompatibilityStatus.COMPATIBLE_ESC_POS -> "ESC/POS"
                CompatibilityStatus.COMPATIBLE_USB_PRINTER_CLASS -> "Class 0x07"
                CompatibilityStatus.INCOMPATIBLE_NO_DRIVER -> "No Driver"
              }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = activeDevice.displayName,
                style = MaterialTheme.typography.headlineSmall,
                color = heroTitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = Color(0x991A221E),
                  border = BorderStroke(0.5.dp, Color(0x33FFFFFF)),
                ) {
                  Text(
                    text = "VID:PID ${activeDevice.vidPidKey}",
                    style = MonoDataStyle,
                    color = heroTitleColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color =
                    if (activeDevice.isCompatible) Color(0xBB0B2917)
                    else Color(0xBB311212),
                  border =
                    BorderStroke(
                      0.5.dp,
                      if (activeDevice.isCompatible) Color(0x664ADE80) else Color(0x66F87171),
                    ),
                ) {
                  Text(
                    text = driverLabel,
                    style = MonoDataStyle,
                    color = if (activeDevice.isCompatible) Color(0xFF4ADE80) else Color(0xFFF87171),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }
          }

          // Primary Hero CTA Row
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNavigate(AppScreen.FILE_PICKER)
              },
              modifier = Modifier.weight(1f).height(48.dp).testTag("home_select_file_button"),
              shape = RoundedCornerShape(16.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = Color(0xFF22C55E),
                  contentColor = Color(0xFF03140A),
                ),
            ) {
              Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(strings.selectFileAction, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Surface(
              modifier =
                Modifier.weight(1f)
                  .height(48.dp)
                  .clip(RoundedCornerShape(16.dp))
                  .clickable {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNavigate(AppScreen.DEVICES)
                  }
                  .testTag("home_devices_button"),
              shape = RoundedCornerShape(16.dp),
              color = Color(0x881A221E),
              border = BorderStroke(1.dp, Color(0x40FFFFFF)),
            ) {
              Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  Icons.Outlined.Usb,
                  contentDescription = null,
                  tint = heroTitleColor,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = strings.connectPrinterAction,
                  style = MaterialTheme.typography.labelLarge,
                  color = heroTitleColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }

    // 3. Asymmetric 2-Column Frosted Glass Bento Telemetry Grid
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        BentoMetricTile(
          icon = Icons.Outlined.Description,
          label = strings.selectedDocumentLabel,
          value =
            selectedDocument?.type?.extensionLabel
              ?: if (isPersian) "خالی" else "None",
          subtitle =
            selectedDocument?.let {
              "${it.pageCount} ${strings.pages} · ${ByteFormatters.formatBytes(it.sizeBytes, isPersian)}"
            } ?: strings.noDocumentSelected,
          accentColor =
            if (selectedDocument != null) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          accentContainer =
            if (selectedDocument != null) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
          isMonoValue = selectedDocument != null,
          onClick = { onNavigate(if (selectedDocument != null) AppScreen.PREVIEW else AppScreen.FILE_PICKER) },
          modifier = Modifier.weight(1f),
        )
        BentoMetricTile(
          icon = Icons.Outlined.History,
          label = strings.recentHistoryTitle,
          value = recentJobs.size.toString(),
          subtitle =
            if (isPersian) {
              if (recentJobs.isEmpty()) "بدون سابقه چاپ" else "سابقه ثبت‌شده محلی"
            } else {
              if (recentJobs.isEmpty()) "No local jobs" else "Saved locally"
            },
          accentColor = statusColors.info,
          accentContainer = statusColors.infoContainer,
          isMonoValue = true,
          modifier = Modifier.weight(1f),
        )
      }
    }

    // 4. Active Document Quick Preview Strip (if selected)
    if (selectedDocument != null) {
      item {
        OutlinedSurfaceCard(
          borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
          modifier =
            Modifier.clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onNavigate(AppScreen.PREVIEW)
            },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(42.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(MaterialTheme.colorScheme.primaryContainer),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Outlined.Preview,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = selectedDocument.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  "${selectedDocument.type.extensionLabel} · ${selectedDocument.pageCount} ${strings.pages} · ${ByteFormatters.formatBytes(selectedDocument.sizeBytes, isPersian)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            IconButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNavigate(AppScreen.PREVIEW)
              },
              modifier = Modifier.testTag("home_open_preview_button"),
            ) {
              Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = strings.openPreviewAction,
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }

    // 5. Print History Section
    item {
      SectionHeader(
        title = strings.recentHistoryTitle,
        trailing =
          if (recentJobs.isNotEmpty()) {
            {
              TextButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onClearHistory()
                },
                colors = ButtonDefaults.textButtonColors(contentColor = statusColors.error),
                modifier = Modifier.testTag("home_clear_history_button"),
              ) {
                Text(strings.clearAll)
              }
            }
          } else null,
      )
    }

    if (recentJobs.isEmpty()) {
      item {
        OutlinedSurfaceCard {
          EmptyStateBlock(
            icon = Icons.Outlined.History,
            title = strings.emptyHistoryTitle,
            hint = strings.emptyHistoryHint,
          )
        }
      }
    } else {
      items(recentJobs, key = { it.id }) { job ->
        HistoryJobCard(
          job = job,
          strings = strings,
          isPersian = isPersian,
          onDelete = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onDeleteJob(job.id)
          },
        )
      }
    }

    item { Spacer(Modifier.height(8.dp)) }
  }

  // Frosted Glass Quick Appearance & Language Panel
  if (showQuickSettings) {
    ModalBottomSheet(
      onDismissRequest = { showQuickSettings = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = statusColors.glassElevated,
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = strings.appearanceTitle,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = if (isPersian) "زبان، جهت چیدمان و تم نمایشگر" else "Language, direction, and theme",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            modifier =
              Modifier.clip(RoundedCornerShape(50))
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onToggleLanguage()
                }
                .testTag("home_language_toggle"),
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Outlined.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = if (isPersian) "English (LTR)" else "فارسی (RTL)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ThemeChip(
            label = strings.themeSystem,
            icon = Icons.Outlined.SettingsBrightness,
            selected = themeMode == ThemeMode.SYSTEM,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSetThemeMode(ThemeMode.SYSTEM)
            },
            tag = "theme_system_chip",
            modifier = Modifier.weight(1f),
          )
          ThemeChip(
            label = strings.themeLight,
            icon = Icons.Outlined.LightMode,
            selected = themeMode == ThemeMode.LIGHT,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSetThemeMode(ThemeMode.LIGHT)
            },
            tag = "theme_light_chip",
            modifier = Modifier.weight(1f),
          )
          ThemeChip(
            label = strings.themeDark,
            icon = Icons.Outlined.DarkMode,
            selected = themeMode == ThemeMode.DARK,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSetThemeMode(ThemeMode.DARK)
            },
            tag = "theme_dark_chip",
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(Modifier.height(10.dp))
      }
    }
  }
}

@Composable
private fun ThemeChip(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  tag: String,
  modifier: Modifier = Modifier,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    modifier = modifier.height(48.dp).testTag(tag),
    shape = RoundedCornerShape(14.dp),
    colors =
      FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
      ),
    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
  )
}

@Composable
private fun HistoryJobCard(
  job: PrintHistoryItem,
  strings: AppStrings,
  isPersian: Boolean,
  onDelete: () -> Unit,
) {
  val statusColors = LocalStatusColors.current
  val (outcomeLabel, fg, bg) =
    when (job.outcome) {
      PrintOutcome.SUCCEEDED -> Triple(strings.outcomeSucceeded, statusColors.ready, statusColors.readyContainer)
      PrintOutcome.FAILED -> Triple(strings.outcomeFailed, statusColors.error, statusColors.errorContainer)
      PrintOutcome.CANCELLED -> Triple(strings.outcomeCancelled, statusColors.warning, statusColors.warningContainer)
      PrintOutcome.INCOMPATIBLE -> Triple(strings.outcomeIncompatible, statusColors.error, statusColors.errorContainer)
    }
  val paper = PaperSize.fromId(job.paperSizeId)
  val formattedDate =
    remember(job.timestampMillis) {
      SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(job.timestampMillis))
    }

  OutlinedSurfaceCard {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = job.documentName,
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        StatusPill(text = outcomeLabel, contentColor = fg, containerColor = bg)
        IconButton(onClick = onDelete) {
          Icon(
            Icons.Outlined.DeleteOutline,
            contentDescription = stringResource(R.string.cd_delete_item),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Text(
        text = "${job.printerName} · ${job.vidPid} · ${job.driverUsed}",
        style = MonoDataStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            "${if (isPersian) paper.displayNameFa else paper.displayNameEn} · ${job.pagesPrinted}p × ${job.copies} · ${ByteFormatters.formatBytes(job.bytesSent, isPersian)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = formattedDate,
          style = MonoDataStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (!job.errorMessage.isNullOrBlank()) {
        Text(
          text = job.errorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = statusColors.error,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
