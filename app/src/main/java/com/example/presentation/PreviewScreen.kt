package com.example.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppStrings
import com.example.domain.AppScreen
import com.example.domain.DocumentType
import com.example.domain.SelectedDocument
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle

@Composable
fun PreviewScreen(
  strings: AppStrings,
  document: SelectedDocument?,
  previewState: PreviewState,
  onChangePage: (Int) -> Unit,
  onNavigate: (AppScreen) -> Unit,
  modifier: Modifier = Modifier,
  onZoomChanged: (Boolean) -> Unit = {},
  pageEdit: com.example.domain.PageEditOptions = com.example.domain.PageEditOptions.Default,
  onUpdatePageEdit: (debounce: Boolean, transform: (com.example.domain.PageEditOptions) -> com.example.domain.PageEditOptions) -> Unit = { _, _ -> },
  onRotate90: () -> Unit = {},
  onResetPageEdits: () -> Unit = {},
  thermalPreview: Boolean = false,
  onToggleThermalPreview: () -> Unit = {},
  onApplyPreset: (com.example.domain.PageEditOptions) -> Unit = { preset -> onUpdatePageEdit(false) { preset } },
  onSharePage: (android.graphics.Bitmap) -> Unit = {},
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  var zoomScale by remember(document?.uriString, previewState.pageIndex) { mutableFloatStateOf(1f) }
  var panX by remember(document?.uriString, previewState.pageIndex) { mutableFloatStateOf(0f) }
  var panY by remember(document?.uriString, previewState.pageIndex) { mutableFloatStateOf(0f) }
  var showEditorSheet by remember { androidx.compose.runtime.mutableStateOf(false) }

  val isZoomed = zoomScale > 1.01f
  androidx.compose.runtime.LaunchedEffect(isZoomed) { onZoomChanged(isZoomed) }
  androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onZoomChanged(false) } }

  Column(
    modifier =
      modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = strings.previewTitle,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.weight(1f),
        maxLines = 1,
      )
      if (document != null) {
        val activeBmp =
          if (thermalPreview && previewState.thermalBitmap != null) previewState.thermalBitmap
          else previewState.bitmap
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          val badgeText =
            if (thermalPreview) strings.thermalPreviewLabel
            else
              when (document.type) {
                DocumentType.PDF -> strings.pdfRendererBadge
                DocumentType.IMAGE -> strings.imagePreviewBadge
                DocumentType.TEXT -> strings.rtlRasterPreviewBadge
              }
          StatusPill(
            text = badgeText,
            contentColor = if (thermalPreview) MaterialTheme.colorScheme.primary else statusColors.info,
            containerColor = if (thermalPreview) MaterialTheme.colorScheme.primaryContainer else statusColors.infoContainer,
            showDot = thermalPreview,
          )
          if (activeBmp != null) {
            IconButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSharePage(activeBmp)
              },
              modifier = Modifier.testTag("preview_share_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = strings.sharePageButton,
                tint = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }

    if (document == null) {
      OutlinedSurfaceCard {
        EmptyStateBlock(
          icon = Icons.Outlined.Preview,
          title = strings.previewEmptyTitle,
          hint = strings.previewEmptyHint,
          action = {
            Button(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNavigate(AppScreen.FILE_PICKER)
              },
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.height(48.dp).testTag("preview_pick_file_button"),
            ) {
              Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(strings.selectFileAction)
            }
          },
        )
      }
      return@Column
    }

    // High-contrast recessed blueprint viewport with subtle phosphor corner marks
    val viewportColor =
      if (statusColors.isDark) Color(0xCC0A0D0C) else statusColors.glassSurface
    val cornerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)

    Surface(
      modifier = Modifier.fillMaxWidth().weight(1f),
      shape = RoundedCornerShape(26.dp),
      color = viewportColor,
      border =
        BorderStroke(
          1.dp,
          if (statusColors.isDark) statusColors.glassSpecular else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(14.dp)
            .pointerInput(document.uriString, previewState.pageIndex) {
              detectTransformGestures { _, pan, zoom, _ ->
                val nextZoom = (zoomScale * zoom).coerceIn(1f, 3f)
                zoomScale = nextZoom
                if (nextZoom <= 1.01f) {
                  panX = 0f
                  panY = 0f
                } else {
                  panX = (panX + pan.x).coerceIn(-600f * nextZoom, 600f * nextZoom)
                  panY = (panY + pan.y).coerceIn(-600f * nextZoom, 600f * nextZoom)
                }
              }
            },
        contentAlignment = Alignment.Center,
      ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
          val len = 14.dp.toPx()
          val sw = 1.4.dp.toPx()
          val w = size.width
          val h = size.height
          // Top-left
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(0f, len), androidx.compose.ui.geometry.Offset(0f, 0f), sw)
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(len, 0f), sw)
          // Top-right
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(w - len, 0f), androidx.compose.ui.geometry.Offset(w, 0f), sw)
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(w, 0f), androidx.compose.ui.geometry.Offset(w, len), sw)
          // Bottom-left
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(0f, h - len), androidx.compose.ui.geometry.Offset(0f, h), sw)
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(0f, h), androidx.compose.ui.geometry.Offset(len, h), sw)
          // Bottom-right
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(w - len, h), androidx.compose.ui.geometry.Offset(w, h), sw)
          drawLine(cornerColor, androidx.compose.ui.geometry.Offset(w, h - len), androidx.compose.ui.geometry.Offset(w, h), sw)
        }
        when {
          previewState.isLoading -> {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
          }
          previewState.errorMessage != null -> {
            InfoBanner(
              text = "${strings.previewErrorTitle}: ${previewState.errorMessage}",
              containerColor = statusColors.errorContainer,
              contentColor = statusColors.error,
            )
          }
          previewState.bitmap != null -> {
            val bmp =
              if (thermalPreview && previewState.thermalBitmap != null) previewState.thermalBitmap
              else previewState.bitmap
            Column(
              modifier = Modifier.verticalScroll(rememberScrollState(), enabled = zoomScale <= 1.01f),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Box(
                modifier =
                  Modifier.shadow(16.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .graphicsLayer {
                      scaleX = zoomScale
                      scaleY = zoomScale
                      translationX = panX
                      translationY = panY
                    },
              ) {
                Image(
                  bitmap = bmp.asImageBitmap(),
                  contentDescription = document.displayName,
                  contentScale = ContentScale.FillWidth,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
              Spacer(Modifier.height(10.dp))
              Surface(
                shape = RoundedCornerShape(50),
                color = statusColors.glassElevated,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
              ) {
                Text(
                  text = strings.widthHeightPx(bmp.width, bmp.height),
                  style = MonoDataStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }
    }

    // Compact Quick Paper-Edit Pill Row
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      androidx.compose.material3.FilledTonalButton(
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          showEditorSheet = true
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier.height(48.dp).testTag("preview_open_editor_button"),
      ) {
        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          text =
            if (pageEdit.hasEdits) "${strings.openPaperEditorButton} •"
            else strings.openPaperEditorButton,
          maxLines = 1,
        )
      }
      androidx.compose.material3.FilterChip(
        selected = thermalPreview,
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onToggleThermalPreview()
        },
        label = { Text(strings.thermalPreviewLabel, maxLines = 1) },
        leadingIcon = {
          Icon(
            Icons.Outlined.Gradient,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier.height(48.dp).testTag("preview_thermal_toggle_button"),
      )
      androidx.compose.material3.FilterChip(
        selected = pageEdit.rotationDegrees != 0,
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onRotate90()
        },
        label = { Text(if (pageEdit.rotationDegrees == 0) strings.rotate90Label else "${pageEdit.rotationDegrees}°") },
        leadingIcon = {
          Icon(
            androidx.compose.material.icons.Icons.AutoMirrored.Outlined.RotateRight,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        },
        shape = RoundedCornerShape(50),
        modifier = Modifier.height(48.dp).testTag("preview_quick_rotate_button"),
      )
      androidx.compose.material3.FilterChip(
        selected = pageEdit.invertColors,
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdatePageEdit(false) { it.copy(invertColors = !it.invertColors) }
        },
        label = { Text(strings.invertColorsLabel) },
        shape = RoundedCornerShape(50),
        modifier = Modifier.height(48.dp).testTag("preview_quick_invert_button"),
      )
      androidx.compose.material3.FilterChip(
        selected = pageEdit.showBorder,
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdatePageEdit(false) { it.copy(showBorder = !it.showBorder) }
        },
        label = { Text(strings.showBorderLabel) },
        shape = RoundedCornerShape(50),
        modifier = Modifier.height(48.dp).testTag("preview_quick_border_button"),
      )
      androidx.compose.material3.FilterChip(
        selected = pageEdit.mirrorHorizontal,
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onUpdatePageEdit(false) { it.copy(mirrorHorizontal = !it.mirrorHorizontal) }
        },
        label = { Text(strings.mirrorHorizontalLabel) },
        shape = RoundedCornerShape(50),
        modifier = Modifier.height(48.dp).testTag("preview_quick_mirror_button"),
      )
    }

    // Floating Frosted Glass Pill Pagination + Zoom Control Toolbar
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(50),
      color = statusColors.glassElevated,
      border =
        BorderStroke(
          1.dp,
          if (statusColors.isDark) statusColors.glassSpecular else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onChangePage(previewState.pageIndex - 1)
            },
            enabled = previewState.pageIndex > 0,
            modifier = Modifier.testTag("preview_prev_page_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
              contentDescription = stringResource(R.string.cd_page_prev),
            )
          }
          Text(
            text = strings.pageIndicator(previewState.pageIndex + 1, document.pageCount),
            style = MaterialTheme.typography.titleSmall,
          )
          IconButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onChangePage(previewState.pageIndex + 1)
            },
            enabled = previewState.pageIndex + 1 < document.pageCount,
            modifier = Modifier.testTag("preview_next_page_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Outlined.KeyboardArrowRight,
              contentDescription = stringResource(R.string.cd_page_next),
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              val next = (zoomScale - 0.25f).coerceAtLeast(1f)
              zoomScale = next
              if (next <= 1.01f) {
                panX = 0f
                panY = 0f
              }
            },
            modifier = Modifier.testTag("preview_zoom_out_button"),
          ) {
            Icon(Icons.Outlined.ZoomOut, contentDescription = stringResource(R.string.cd_zoom_out))
          }
          Text(
            text = "${(zoomScale * 100).toInt()}%",
            style = MonoDataStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
              Modifier.clip(RoundedCornerShape(8.dp))
                .clickable {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  zoomScale = 1f
                  panX = 0f
                  panY = 0f
                }
                .padding(horizontal = 4.dp, vertical = 4.dp),
          )
          IconButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              zoomScale = (zoomScale + 0.25f).coerceAtMost(3f)
            },
            modifier = Modifier.testTag("preview_zoom_in_button"),
          ) {
            Icon(Icons.Outlined.ZoomIn, contentDescription = stringResource(R.string.cd_zoom_in))
          }
          if (zoomScale > 1.01f) {
            IconButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                zoomScale = 1f
                panX = 0f
                panY = 0f
              },
              modifier = Modifier.testTag("preview_zoom_reset_button"),
            ) {
              Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset zoom")
            }
          }
        }
      }
    }

    Button(
      onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onNavigate(AppScreen.SETTINGS)
      },
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().height(50.dp).testTag("preview_go_settings_button"),
    ) {
      Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(strings.goToPrintSettings)
    }
  }

  if (showEditorSheet) {
    val activeBmp =
      if (thermalPreview && previewState.thermalBitmap != null) previewState.thermalBitmap
      else previewState.bitmap
    PaperEditorSheet(
      strings = strings,
      options = pageEdit,
      onUpdate = onUpdatePageEdit,
      onRotate90 = onRotate90,
      onReset = onResetPageEdits,
      onDismiss = { showEditorSheet = false },
      previewBitmap = activeBmp,
      thermalPreview = thermalPreview,
      onToggleThermalPreview = onToggleThermalPreview,
      onApplyPreset = onApplyPreset,
    )
  }
}
