package com.example.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.AppStrings
import com.example.domain.DitherMode
import com.example.domain.DriverId
import com.example.domain.PageRangeParser
import com.example.domain.PaperCategory
import com.example.domain.PaperSize
import com.example.domain.PrintConfig
import com.example.domain.SelectedDocument
import com.example.domain.UsbDeviceInfo
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle

@Composable
fun PrintSettingsScreen(
  strings: AppStrings,
  language: AppLanguage,
  config: PrintConfig,
  document: SelectedDocument?,
  activeDevice: UsbDeviceInfo?,
  pageValidation: PageRangeParser.ParseResult?,
  onUpdateCopies: (Int) -> Unit,
  onUpdatePrintAll: (Boolean) -> Unit,
  onUpdateCustomRange: (String) -> Unit,
  onUpdatePaperSize: (PaperSize) -> Unit,
  onUpdateDpi: (Int) -> Unit,
  onUpdateDither: (DitherMode) -> Unit,
  onUpdateDriver: (DriverId) -> Unit,
  onUpdateFeedLines: (Int) -> Unit,
  onUpdateAutoCut: (Boolean) -> Unit,
  onStartPrint: () -> Unit,
  modifier: Modifier = Modifier,
  onUpdatePageEdit: (debounce: Boolean, transform: (com.example.domain.PageEditOptions) -> com.example.domain.PageEditOptions) -> Unit = { _, _ -> },
  onRotate90: () -> Unit = {},
  onResetPageEdits: () -> Unit = {},
  previewBitmap: android.graphics.Bitmap? = null,
  thermalPreview: Boolean = false,
  onToggleThermalPreview: () -> Unit = {},
  onApplyPreset: (com.example.domain.PageEditOptions) -> Unit = { preset -> onUpdatePageEdit(false) { preset } },
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val isPersian = language == AppLanguage.PERSIAN
  var selectedCategory by remember { mutableStateOf<PaperCategory?>(null) }
  var showEditorSheet by remember { mutableStateOf(false) }

  val filteredPapers =
    remember(selectedCategory) {
      if (selectedCategory == null) PaperSize.allPresets
      else PaperSize.allPresets.filter { it.category == selectedCategory }
    }

  val rangeInvalid = !config.printAllPages && pageValidation is PageRangeParser.ParseResult.Invalid
  val selectedPagesCount =
    when (pageValidation) {
      is PageRangeParser.ParseResult.Valid -> pageValidation.zeroBasedIndices.size
      else -> 0
    }

  val blockReason =
    when {
      document == null -> strings.startPrintDisabledNoFile
      activeDevice == null -> strings.startPrintDisabledNoPrinter
      !activeDevice.isCompatible -> strings.startPrintDisabledIncompatible
      !activeDevice.hasPermission -> strings.startPrintDisabledNoPermission
      rangeInvalid -> strings.startPrintDisabledInvalidRange
      else -> null
    }

  val chipColors =
    FilterChipDefaults.filterChipColors(
      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
    )

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
        text = strings.settingsTitle,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }

    // 1. Top 2-Column Bento Row: Copies Stepper & Resolution (DPI)
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedSurfaceCard(modifier = Modifier.weight(1f)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = strings.copiesSectionTitle,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onUpdateCopies(config.copies - 1)
                },
                enabled = config.copies > 1,
                modifier = Modifier.testTag("copies_minus_button"),
              ) {
                Icon(Icons.Filled.Remove, contentDescription = "-")
              }
              Text(
                text = config.copies.toString(),
                style = MonoDataStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
                color = MaterialTheme.colorScheme.primary,
              )
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onUpdateCopies(config.copies + 1)
                },
                enabled = config.copies < 99,
                modifier = Modifier.testTag("copies_plus_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = "+")
              }
            }
          }
        }

        OutlinedSurfaceCard(modifier = Modifier.weight(1f)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = strings.renderQualitySection,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilterChip(
                selected = config.dpi == 203,
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onUpdateDpi(203)
                },
                label = { Text("203", maxLines = 1) },
                shape = RoundedCornerShape(12.dp),
                colors = chipColors,
                modifier = Modifier.weight(1f).height(48.dp).testTag("dpi_203_chip"),
              )
              FilterChip(
                selected = config.dpi == 300,
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onUpdateDpi(300)
                },
                label = { Text("300", maxLines = 1) },
                shape = RoundedCornerShape(12.dp),
                colors = chipColors,
                modifier = Modifier.weight(1f).height(48.dp).testTag("dpi_300_chip"),
              )
            }
          }
        }
      }
    }

    // 2. Page Range Bento Card with AnimatedVisibility
    item {
      OutlinedSurfaceCard {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(strings.pageRangeSectionTitle, style = MaterialTheme.typography.titleSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = config.printAllPages,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdatePrintAll(true)
              },
              label = { Text(strings.allPagesOption) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
              modifier = Modifier.height(48.dp).testTag("range_all_chip"),
            )
            FilterChip(
              selected = !config.printAllPages,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdatePrintAll(false)
              },
              label = { Text(strings.customRangeOption) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
              modifier = Modifier.height(48.dp).testTag("range_custom_chip"),
            )
          }

          AnimatedVisibility(
            visible = !config.printAllPages,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
          ) {
            OutlinedTextField(
              value = config.customPageRange,
              onValueChange = onUpdateCustomRange,
              placeholder = { Text(strings.pageRangePlaceholder) },
              supportingText = {
                Text(
                  text =
                    if (rangeInvalid) strings.pageRangeInvalidError else strings.pageRangeHelper,
                  color = if (rangeInvalid) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              },
              isError = rangeInvalid,
              singleLine = true,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.fillMaxWidth().testTag("custom_page_range_input"),
            )
          }

          if (document != null && selectedPagesCount > 0) {
            Text(
              text = strings.selectedPagesSummary(selectedPagesCount, config.copies),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // 3. 20 Standard Paper Sizes
    item {
      SectionHeader(
        title = strings.paperSizeSectionTitle,
        trailing = {
          StatusPill(
            text = strings.paperCountBadge(PaperSize.allPresets.size),
            contentColor = statusColors.info,
            containerColor = statusColors.infoContainer,
            showDot = false,
          )
        },
      )
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CategoryChip(strings.paperCategoryAll, selectedCategory == null) {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          selectedCategory = null
        }
        CategoryChip(strings.paperCategoryThermal, selectedCategory == PaperCategory.THERMAL_ROLL) {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          selectedCategory = PaperCategory.THERMAL_ROLL
        }
        CategoryChip(strings.paperCategoryIsoA, selectedCategory == PaperCategory.ISO_A) {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          selectedCategory = PaperCategory.ISO_A
        }
        CategoryChip(strings.paperCategoryIsoB, selectedCategory == PaperCategory.ISO_B) {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          selectedCategory = PaperCategory.ISO_B
        }
        CategoryChip(strings.paperCategoryUs, selectedCategory == PaperCategory.US_STANDARD) {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          selectedCategory = PaperCategory.US_STANDARD
        }
        CategoryChip(strings.paperCategoryLabel, selectedCategory == PaperCategory.LABEL) {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          selectedCategory = PaperCategory.LABEL
        }
      }
    }

    item {
      OutlinedSurfaceCard {
        Column(modifier = Modifier.fillMaxWidth()) {
          filteredPapers.forEachIndexed { idx, paper ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val isSelected = paper == config.paperSize
            Surface(
              color =
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
                else androidx.compose.ui.graphics.Color.Transparent,
              modifier =
                Modifier.fillMaxWidth().clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onUpdatePaperSize(paper)
                },
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                PaperRatioPreview(
                  widthMm = paper.widthMm,
                  heightMm = paper.heightMm,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (isPersian) paper.displayNameFa else paper.displayNameEn,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = "${paper.dimensionsMmLabel()} · ${paper.widthPixels(config.dpi)}×${paper.heightPixels(config.dpi)} px",
                    style = MonoDataStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (isSelected) {
                  StatusPill(
                    text = strings.selectedBadge,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    showDot = false,
                  )
                }
              }
            }
          }
        }
      }
    }

    if (config.paperSize.widthMm > 80.0) {
      item {
        InfoBanner(
          text = strings.driverScaleWarning,
          icon = Icons.Outlined.WarningAmber,
          containerColor = statusColors.warningContainer,
          contentColor = statusColors.warning,
        )
      }
    }

    // 3b. Paper & Page Layout Editing Bento Card
    item {
      val edit = config.pageEdit
      val editTags =
        buildList {
          if (edit.orientation == com.example.domain.PageOrientation.LANDSCAPE) add(strings.landscapeOption)
          if (edit.rotationDegrees != 0) add("${edit.rotationDegrees}°")
          if (edit.marginMm > 0) add("${edit.marginMm}mm")
          if (edit.scaleMode != com.example.domain.PageScaleMode.FIT) {
            add(if (edit.scaleMode == com.example.domain.PageScaleMode.FILL) strings.scaleFill else strings.scaleActual)
          }
          if (edit.brightness != 0) add("B${if (edit.brightness > 0) "+${edit.brightness}" else edit.brightness}")
          if (edit.contrast != 0) add("C${if (edit.contrast > 0) "+${edit.contrast}" else edit.contrast}")
          if (edit.ditherThreshold != 160) add("T${edit.ditherThreshold}")
          if (edit.autoTrimMargins) add(strings.autoTrimLabel)
          if (edit.headerText.isNotBlank()) add("\"${edit.headerText.take(14)}\"")
          if (edit.invertColors) add(strings.invertColorsLabel)
          if (edit.mirrorHorizontal) add(strings.mirrorHorizontalLabel)
          if (edit.showBorder) add(strings.showBorderLabel)
          if (edit.showPageNumber) add("#")
        }
      OutlinedSurfaceCard(
        borderColor = if (edit.hasEdits) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else null,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.pageEditorTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                text = if (editTags.isEmpty()) strings.pageEditSummaryDefault else editTags.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (edit.hasEdits) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.FilledTonalButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                showEditorSheet = true
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.height(48.dp).testTag("settings_open_paper_editor_button"),
            ) {
              Text(strings.openPaperEditorButton, maxLines = 1)
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = edit.orientation == com.example.domain.PageOrientation.LANDSCAPE,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdatePageEdit(false) {
                  it.copy(
                    orientation =
                      if (it.orientation == com.example.domain.PageOrientation.PORTRAIT)
                        com.example.domain.PageOrientation.LANDSCAPE
                      else com.example.domain.PageOrientation.PORTRAIT
                  )
                }
              },
              label = { Text(strings.landscapeOption) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
            FilterChip(
              selected = edit.rotationDegrees != 0,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRotate90()
              },
              label = { Text(if (edit.rotationDegrees == 0) strings.rotate90Label else "${edit.rotationDegrees}°") },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
            FilterChip(
              selected = edit.invertColors,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdatePageEdit(false) { it.copy(invertColors = !it.invertColors) }
              },
              label = { Text(strings.invertColorsLabel) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
            FilterChip(
              selected = edit.showBorder,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdatePageEdit(false) { it.copy(showBorder = !it.showBorder) }
              },
              label = { Text(strings.showBorderLabel) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
          }
        }
      }
    }

    // 4. Dithering, Driver & Feed/Cut Bento Card
    item {
      OutlinedSurfaceCard {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(strings.ditherModeLabel, style = MaterialTheme.typography.titleSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = config.ditherMode == DitherMode.FLOYD_STEINBERG,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateDither(DitherMode.FLOYD_STEINBERG)
              },
              label = { Text(strings.ditherFloyd) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
            FilterChip(
              selected = config.ditherMode == DitherMode.THRESHOLD,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateDither(DitherMode.THRESHOLD)
              },
              label = { Text(strings.ditherThreshold) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Text(strings.driverSelectionSection, style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = config.driverPreference == DriverId.AUTO,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateDriver(DriverId.AUTO)
              },
              label = { Text(strings.autoDriverLabel) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
            FilterChip(
              selected = config.driverPreference == DriverId.ESC_POS,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateDriver(DriverId.ESC_POS)
              },
              label = { Text(strings.escPosDriverName) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
            FilterChip(
              selected = config.driverPreference == DriverId.USB_PRINTER_CLASS,
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateDriver(DriverId.USB_PRINTER_CLASS)
              },
              label = { Text(strings.usbClassDriverName) },
              shape = RoundedCornerShape(12.dp),
              colors = chipColors,
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Text(strings.feedAndCutSection, style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(strings.feedLinesLabel, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onUpdateFeedLines(config.feedLines - 1)
                },
                enabled = config.feedLines > 0,
              ) {
                Icon(Icons.Filled.Remove, contentDescription = "-")
              }
              Text(config.feedLines.toString(), style = MonoDataStyle)
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onUpdateFeedLines(config.feedLines + 1)
                },
                enabled = config.feedLines < 12,
              ) {
                Icon(Icons.Filled.Add, contentDescription = "+")
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.autoCutLabel, style = MaterialTheme.typography.bodyMedium)
              Text(
                strings.autoCutHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = config.autoCut,
              onCheckedChange = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onUpdateAutoCut(it)
              },
              modifier = Modifier.testTag("auto_cut_switch"),
            )
          }

          InfoBanner(
            text = strings.rtlRasterTextNote,
            containerColor = statusColors.infoContainer,
            contentColor = statusColors.info,
          )
        }
      }
    }

    if (blockReason != null) {
      item {
        Surface(
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, statusColors.warning),
          color = statusColors.warningContainer,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = blockReason,
            style = MaterialTheme.typography.bodySmall,
            color = statusColors.warning,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
    }

    item {
      Button(
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onStartPrint()
        },
        enabled = blockReason == null,
        shape = RoundedCornerShape(18.dp),
        modifier =
          Modifier.fillMaxWidth()
            .height(54.dp)
            .then(
              if (blockReason == null) {
                Modifier.shadow(
                  elevation = 14.dp,
                  shape = RoundedCornerShape(18.dp),
                  ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                  spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                )
              } else Modifier
            )
            .testTag("start_print_button"),
      ) {
        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(strings.startPrintButton, style = MaterialTheme.typography.labelLarge)
      }
    }

    item { Spacer(Modifier.height(8.dp)) }
  }

  if (showEditorSheet) {
    PaperEditorSheet(
      strings = strings,
      options = config.pageEdit,
      onUpdate = onUpdatePageEdit,
      onRotate90 = onRotate90,
      onReset = onResetPageEdits,
      onDismiss = { showEditorSheet = false },
      previewBitmap = previewBitmap,
      thermalPreview = thermalPreview,
      onToggleThermalPreview = onToggleThermalPreview,
      onApplyPreset = onApplyPreset,
    )
  }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    shape = RoundedCornerShape(12.dp),
    colors =
      FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      ),
    label = { Text(label, maxLines = 1) },
  )
}
