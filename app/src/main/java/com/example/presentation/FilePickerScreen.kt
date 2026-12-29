package com.example.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.AppStrings
import com.example.core.ByteFormatters
import com.example.domain.AppScreen
import com.example.domain.SelectedDocument
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle

@Composable
fun FilePickerScreen(
  strings: AppStrings,
  language: AppLanguage,
  selectedDocument: SelectedDocument?,
  fileError: String?,
  onLaunchPicker: () -> Unit,
  onClearDocument: () -> Unit,
  onNavigate: (AppScreen) -> Unit,
  modifier: Modifier = Modifier,
  onGenerateTestPage: () -> Unit = {},
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val isPersian = language == AppLanguage.PERSIAN
  val dashColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = strings.filePickerTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = strings.filePickerSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Tactile Glass Dashed SAF Drop-Zone Card layered over bespoke document blueprint art
    item {
      val dropShape = RoundedCornerShape(26.dp)
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .clip(dropShape)
            .background(androidx.compose.ui.graphics.Color(0xFF0B0F0D))
            .clickable {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onLaunchPicker()
            },
      ) {
        HardwareArtwork(
          drawableRes = com.example.R.drawable.img_empty_document_drop_1798531869176,
          contentDescription = strings.chooseDocumentButton,
          contentScale = androidx.compose.ui.layout.ContentScale.Crop,
          alpha = 0.72f,
          modifier = Modifier.matchParentSize(),
        )
        Box(
          modifier =
            Modifier.matchParentSize()
              .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                  listOf(
                    androidx.compose.ui.graphics.Color(0x88070908),
                    androidx.compose.ui.graphics.Color(0xCC070908),
                  )
                )
              )
        )
        Canvas(modifier = Modifier.matchParentSize()) {
          val strokeWidth = 1.6.dp.toPx()
          val dash = 9.dp.toPx()
          val gap = 6.dp.toPx()
          drawRoundRect(
            color = dashColor,
            cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx()),
            style =
              Stroke(
                width = strokeWidth,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, gap), 0f),
              ),
          )
        }
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.size(58.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(androidx.compose.ui.graphics.Color(0xBB0B2917)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Outlined.FolderOpen,
              contentDescription = null,
              tint = androidx.compose.ui.graphics.Color(0xFF4ADE80),
              modifier = Modifier.size(28.dp),
            )
          }
          Text(
            text = strings.chooseDocumentButton,
            style = MaterialTheme.typography.titleMedium,
            color = androidx.compose.ui.graphics.Color(0xFFF3F8F5),
            textAlign = TextAlign.Center,
          )
          Text(
            text = "PDF · JPG · JPEG · PNG · TXT",
            style = MonoDataStyle,
            color = androidx.compose.ui.graphics.Color(0xFFB5C4BC),
          )
          Spacer(Modifier.height(4.dp))
          Button(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onLaunchPicker()
            },
            shape = RoundedCornerShape(16.dp),
            colors =
              androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = androidx.compose.ui.graphics.Color(0xFF22C55E),
                contentColor = androidx.compose.ui.graphics.Color(0xFF03140A),
              ),
            modifier = Modifier.height(48.dp).testTag("open_saf_picker_button"),
          ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(strings.chooseDocumentButton)
          }
        }
      }
    }

    item {
      FilledTonalButton(
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onGenerateTestPage()
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("generate_test_page_button"),
      ) {
        Icon(Icons.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(strings.generateTestPageButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    if (!fileError.isNullOrBlank()) {
      item {
        InfoBanner(
          text = "${strings.fileReadError}\n$fileError",
          icon = Icons.Outlined.WarningAmber,
          containerColor = statusColors.errorContainer,
          contentColor = statusColors.error,
        )
      }
    }

    if (selectedDocument != null) {
      item { SectionHeader(title = strings.currentFileTitle) }
      item {
        OutlinedSurfaceCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = selectedDocument.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Spacer(Modifier.width(8.dp))
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = selectedDocument.type.extensionLabel,
                  style = MonoDataStyle,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            KeyValueRow(label = strings.mimeTypeLabel, value = selectedDocument.mimeType, isMono = true)
            KeyValueRow(
              label = strings.fileSizeLabel,
              value = ByteFormatters.formatBytes(selectedDocument.sizeBytes, isPersian),
            )
            KeyValueRow(
              label = strings.totalPagesLabel,
              value = "${selectedDocument.pageCount} ${strings.pages}",
            )
            if (selectedDocument.isTruncated) {
              InfoBanner(
                text =
                  if (isPersian) {
                    "هشدار: حجم فایل متنی بیشتر از ۲۵۶ کیلوبایت است؛ تنها بخش ابتدایی بارگذاری شده است."
                  } else {
                    "Warning: Text file exceeds 256 KB; only the first portion was loaded for memory safety."
                  },
                icon = Icons.Outlined.WarningAmber,
                containerColor = statusColors.warningContainer,
                contentColor = statusColors.warning,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Button(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onNavigate(AppScreen.PREVIEW)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("file_preview_now_button"),
              ) {
                Icon(Icons.Outlined.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.previewNowButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              FilledTonalButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onNavigate(AppScreen.SETTINGS)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("file_settings_now_button"),
              ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.settingsNowButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            OutlinedButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClearDocument()
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("file_clear_button"),
            ) {
              Text(strings.clearFileButton)
            }
          }
        }
      }
    }

    // 3-Column Bento Supported Format Tiles
    item { SectionHeader(title = strings.supportedFormatsTitle) }
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FormatBentoTile(
          icon = Icons.Outlined.PictureAsPdf,
          badge = "PDF",
          desc = strings.formatPdfDesc,
          modifier = Modifier.weight(1f),
        )
        FormatBentoTile(
          icon = Icons.Outlined.Image,
          badge = "IMG",
          desc = strings.formatImageDesc,
          modifier = Modifier.weight(1f),
        )
        FormatBentoTile(
          icon = Icons.Outlined.Description,
          badge = "TXT",
          desc = strings.formatTextDesc,
          modifier = Modifier.weight(1f),
        )
      }
    }

    item { Spacer(Modifier.height(8.dp)) }
  }
}

@Composable
private fun FormatBentoTile(
  icon: ImageVector,
  badge: String,
  desc: String,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(20.dp),
    color = statusColors.glassSurface,
    border =
      androidx.compose.foundation.BorderStroke(
        1.dp,
        if (statusColors.isDark) statusColors.glassSpecular else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.Start,
    ) {
      Box(
        modifier =
          Modifier.size(36.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(19.dp),
        )
      }
      Text(text = badge, style = MonoDataStyle, color = MaterialTheme.colorScheme.onSurface)
      Text(
        text = desc,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
