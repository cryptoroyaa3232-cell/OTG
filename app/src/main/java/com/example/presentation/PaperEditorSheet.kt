package com.example.presentation

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BorderOuter
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.StayCurrentLandscape
import androidx.compose.material.icons.outlined.StayCurrentPortrait
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AppStrings
import com.example.domain.PageEditOptions
import com.example.domain.PageOrientation
import com.example.domain.PageScaleMode
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import kotlin.math.roundToInt

/**
 * Frosted glass ModalBottomSheet providing real non-destructive paper & page editing:
 * live miniature preview + 1-bit thermal toggle, one-tap presets, orientation, 90° rotation,
 * scale mode, auto-trim, margins (mm), brightness, contrast, dither threshold, custom RTL/LTR
 * header stamp, invert, mirror, cut border, and footer page numbering.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperEditorSheet(
  strings: AppStrings,
  options: PageEditOptions,
  onUpdate: (debounce: Boolean, transform: (PageEditOptions) -> PageEditOptions) -> Unit,
  onRotate90: () -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
  previewBitmap: Bitmap? = null,
  thermalPreview: Boolean = false,
  onToggleThermalPreview: () -> Unit = {},
  onApplyPreset: (PageEditOptions) -> Unit = { preset -> onUpdate(false) { preset } },
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val chipColors =
    FilterChipDefaults.filterChipColors(
      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
      selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
    )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = statusColors.glassElevated,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Sheet header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = strings.pageEditorTitle,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = strings.pageEditorSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onReset()
          },
          enabled = options.hasEdits,
          modifier = Modifier.testTag("paper_editor_reset_button"),
        ) {
          Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.resetEditsButton, maxLines = 1)
        }
      }

      // Live Miniature Preview with 1-bit Thermal B&W toggle
      if (previewBitmap != null) {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          color = if (statusColors.isDark) Color(0xCC0A0D0C) else statusColors.glassSurface,
          border =
            BorderStroke(
              1.dp,
              if (thermalPreview) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
              else MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 120.dp, max = 180.dp),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier =
                  Modifier.shadow(8.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White),
              ) {
                Image(
                  bitmap = previewBitmap.asImageBitmap(),
                  contentDescription = strings.pageEditorTitle,
                  contentScale = ContentScale.Fit,
                  modifier = Modifier.heightIn(max = 176.dp),
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.widthHeightPx(previewBitmap.width, previewBitmap.height),
                style = MonoDataStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              FilterChip(
                selected = thermalPreview,
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onToggleThermalPreview()
                },
                label = { Text(strings.thermalPreviewLabel, maxLines = 1) },
                leadingIcon = {
                  Icon(Icons.Outlined.Gradient, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                shape = RoundedCornerShape(50),
                colors = chipColors,
                modifier = Modifier.height(48.dp).testTag("editor_thermal_preview_toggle"),
              )
            }
          }
        }
      }

      // One-tap quick edit presets
      Text(strings.presetsLabel, style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val presets =
          listOf(
            Triple(strings.presetDefault, PageEditOptions.Default, "edit_preset_default"),
            Triple(strings.presetReceipt, PageEditOptions.ReceiptCrisp, "edit_preset_receipt"),
            Triple(strings.presetPhoto, PageEditOptions.PhotoHighContrast, "edit_preset_photo"),
            Triple(strings.presetLabel, PageEditOptions.LabelInverted, "edit_preset_label"),
          )
        presets.forEach { (label, preset, tag) ->
          val comparable =
            if (preset == PageEditOptions.Default) options
            else options.copy(headerText = preset.headerText)
          val selected = comparable == preset
          FilterChip(
            selected = selected,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onApplyPreset(preset)
            },
            label = { Text(label, maxLines = 1) },
            leadingIcon = {
              Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            shape = RoundedCornerShape(12.dp),
            colors = chipColors,
            modifier = Modifier.height(48.dp).testTag(tag),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // Orientation & 90° Rotation
      Text(strings.orientationLabel, style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = options.orientation == PageOrientation.PORTRAIT,
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onUpdate(false) { it.copy(orientation = PageOrientation.PORTRAIT) }
          },
          label = { Text(strings.portraitOption, maxLines = 1) },
          leadingIcon = { Icon(Icons.Outlined.StayCurrentPortrait, contentDescription = null, modifier = Modifier.size(18.dp)) },
          shape = RoundedCornerShape(12.dp),
          colors = chipColors,
          modifier = Modifier.height(48.dp).testTag("edit_orientation_portrait"),
        )
        FilterChip(
          selected = options.orientation == PageOrientation.LANDSCAPE,
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onUpdate(false) { it.copy(orientation = PageOrientation.LANDSCAPE) }
          },
          label = { Text(strings.landscapeOption, maxLines = 1) },
          leadingIcon = { Icon(Icons.Outlined.StayCurrentLandscape, contentDescription = null, modifier = Modifier.size(18.dp)) },
          shape = RoundedCornerShape(12.dp),
          colors = chipColors,
          modifier = Modifier.height(48.dp).testTag("edit_orientation_landscape"),
        )
        FilterChip(
          selected = options.rotationDegrees != 0,
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onRotate90()
          },
          label = {
            Text(
              if (options.rotationDegrees == 0) strings.rotate90Label else "${options.rotationDegrees}°",
              maxLines = 1,
            )
          },
          leadingIcon = { Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
          shape = RoundedCornerShape(12.dp),
          colors = chipColors,
          modifier = Modifier.height(48.dp).testTag("edit_rotate_90"),
        )
      }

      // Scale Mode
      Text(strings.scaleModeLabel, style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(
          Triple(PageScaleMode.FIT, strings.scaleFit, "edit_scale_fit"),
          Triple(PageScaleMode.FILL, strings.scaleFill, "edit_scale_fill"),
          Triple(PageScaleMode.ACTUAL, strings.scaleActual, "edit_scale_actual"),
        ).forEach { (mode, label, tag) ->
          FilterChip(
            selected = options.scaleMode == mode,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onUpdate(false) { it.copy(scaleMode = mode) }
            },
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            shape = RoundedCornerShape(12.dp),
            colors = chipColors,
            modifier = Modifier.weight(1f).height(48.dp).testTag(tag),
          )
        }
      }

      // Sliders: Margins (mm), Brightness, Contrast, Dither Threshold
      EditorSliderRow(
        icon = Icons.Outlined.CropFree,
        label = strings.marginMmLabel,
        valueText = "${options.marginMm} mm",
        value = options.marginMm.toFloat(),
        valueRange = 0f..20f,
        steps = 19,
        onValueChange = { v ->
          onUpdate(true) { it.copy(marginMm = v.roundToInt().coerceIn(0, 20)) }
        },
      )

      EditorSliderRow(
        icon = Icons.Outlined.LightMode,
        label = strings.brightnessLabel,
        valueText = if (options.brightness > 0) "+${options.brightness}" else "${options.brightness}",
        value = options.brightness.toFloat(),
        valueRange = -50f..50f,
        steps = 19,
        onValueChange = { v ->
          onUpdate(true) { it.copy(brightness = (v.roundToInt() / 5) * 5) }
        },
      )

      EditorSliderRow(
        icon = Icons.Outlined.Contrast,
        label = strings.contrastLabel,
        valueText = if (options.contrast > 0) "+${options.contrast}" else "${options.contrast}",
        value = options.contrast.toFloat(),
        valueRange = -50f..50f,
        steps = 19,
        onValueChange = { v ->
          onUpdate(true) { it.copy(contrast = (v.roundToInt() / 5) * 5) }
        },
      )

      EditorSliderRow(
        icon = Icons.Outlined.Gradient,
        label = strings.ditherThresholdLabel,
        valueText = "${options.ditherThreshold}",
        value = options.ditherThreshold.toFloat(),
        valueRange = 80f..220f,
        steps = 27,
        onValueChange = { v ->
          val snapped = ((v.roundToInt() / 5) * 5).coerceIn(80, 220)
          onUpdate(true) { it.copy(ditherThreshold = snapped) }
        },
      )

      // Custom RTL/LTR header text stamp
      OutlinedTextField(
        value = options.headerText,
        onValueChange = { text ->
          val clamped = text.replace('\n', ' ').take(60)
          onUpdate(true) { it.copy(headerText = clamped) }
        },
        label = { Text(strings.headerTextLabel) },
        placeholder = { Text(strings.headerTextPlaceholder) },
        leadingIcon = { Icon(Icons.Outlined.TextFields, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("edit_header_text_input"),
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      // Toggles
      EditorToggleRow(
        icon = Icons.Outlined.Crop,
        label = strings.autoTrimLabel,
        checked = options.autoTrimMargins,
        tag = "edit_autotrim_switch",
        onCheckedChange = { checked ->
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdate(false) { it.copy(autoTrimMargins = checked) }
        },
      )
      EditorToggleRow(
        icon = Icons.Outlined.InvertColors,
        label = strings.invertColorsLabel,
        checked = options.invertColors,
        tag = "edit_invert_switch",
        onCheckedChange = { checked ->
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdate(false) { it.copy(invertColors = checked) }
        },
      )
      EditorToggleRow(
        icon = Icons.Outlined.Flip,
        label = strings.mirrorHorizontalLabel,
        checked = options.mirrorHorizontal,
        tag = "edit_mirror_switch",
        onCheckedChange = { checked ->
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdate(false) { it.copy(mirrorHorizontal = checked) }
        },
      )
      EditorToggleRow(
        icon = Icons.Outlined.BorderOuter,
        label = strings.showBorderLabel,
        checked = options.showBorder,
        tag = "edit_border_switch",
        onCheckedChange = { checked ->
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdate(false) { it.copy(showBorder = checked) }
        },
      )
      EditorToggleRow(
        icon = Icons.Outlined.FormatListNumbered,
        label = strings.showPageNumberLabel,
        checked = options.showPageNumber,
        tag = "edit_pagenumber_switch",
        onCheckedChange = { checked ->
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdate(false) { it.copy(showPageNumber = checked) }
        },
      )

      Spacer(Modifier.height(10.dp))
    }
  }
}

@Composable
private fun EditorSliderRow(
  icon: ImageVector,
  label: String,
  valueText: String,
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  steps: Int,
  onValueChange: (Float) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
      }
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
      ) {
        Text(
          text = valueText,
          style = MonoDataStyle,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = valueRange,
      steps = steps,
      colors =
        SliderDefaults.colors(
          thumbColor = MaterialTheme.colorScheme.primary,
          activeTrackColor = MaterialTheme.colorScheme.primary,
          inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    )
  }
}

@Composable
private fun EditorToggleRow(
  icon: ImageVector,
  label: String,
  checked: Boolean,
  tag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.weight(1f),
    ) {
      Icon(
        icon,
        contentDescription = null,
        tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(tag),
    )
  }
}
