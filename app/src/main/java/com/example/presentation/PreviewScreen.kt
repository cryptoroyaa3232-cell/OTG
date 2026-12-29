package com.example.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppStrings
import com.example.domain.AppScreen
import com.example.domain.DocumentType
import com.example.domain.PageEditOptions
import com.example.domain.SelectedDocument
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import kotlinx.coroutines.launch

private const val MAX_PREVIEW_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f

@Composable
fun PreviewScreen(
  strings: AppStrings,
  document: SelectedDocument?,
  previewState: PreviewState,
  onChangePage: (Int) -> Unit,
  onNavigate: (AppScreen) -> Unit,
  modifier: Modifier = Modifier,
  onZoomChanged: (Boolean) -> Unit = {},
  pageEdit: PageEditOptions = PageEditOptions.Default,
  onUpdatePageEdit: (debounce: Boolean, transform: (PageEditOptions) -> PageEditOptions) -> Unit = { _, _ -> },
  onRotate90: () -> Unit = {},
  onResetPageEdits: () -> Unit = {},
  thermalPreview: Boolean = false,
  onToggleThermalPreview: () -> Unit = {},
  onApplyPreset: (PageEditOptions) -> Unit = { preset -> onUpdatePageEdit(false) { preset } },
  onSharePage: (android.graphics.Bitmap) -> Unit = {},
  onRequestThumbnail: (Int) -> Unit = {},
  onLoadCropBase: () -> Unit = {},
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  // Smooth spring-driven zoom & pan state (reset cleanly when document or page changes)
  val zoomAnim = remember(document?.uriString, previewState.pageIndex) { Animatable(1f) }
  val panXAnim = remember(document?.uriString, previewState.pageIndex) { Animatable(0f) }
  val panYAnim = remember(document?.uriString, previewState.pageIndex) { Animatable(0f) }
  var viewportSize by remember { mutableStateOf(IntSize.Zero) }
  var imageSize by remember { mutableStateOf(IntSize.Zero) }

  var showEditorSheet by remember { mutableStateOf(false) }
  var showJumpDialog by remember { mutableStateOf(false) }
  var isCropMode by remember(document?.uriString, previewState.pageIndex) { mutableStateOf(false) }
  var draftCrop by remember { mutableStateOf(CropRect()) }

  val isZoomed = zoomAnim.value > 1.02f
  val lockPagerSwipe = isZoomed || isCropMode
  LaunchedEffect(lockPagerSwipe) { onZoomChanged(lockPagerSwipe) }
  DisposableEffect(Unit) { onDispose { onZoomChanged(false) } }

  fun clampPan(x: Float, y: Float, zoom: Float, rubberPad: Float = 0f): Pair<Float, Float> {
    if (zoom <= 1.01f) return 0f to 0f
    val maxX = ((imageSize.width * zoom - viewportSize.width) / 2f).coerceAtLeast(0f) + rubberPad
    val maxY = ((imageSize.height * zoom - viewportSize.height) / 2f).coerceAtLeast(0f) + rubberPad
    return x.coerceIn(-maxX, maxX) to y.coerceIn(-maxY, maxY)
  }

  fun animateZoomTo(targetZoom: Float, anchorX: Float = 0f, anchorY: Float = 0f) {
    val clampedZ = targetZoom.coerceIn(1f, MAX_PREVIEW_ZOOM)
    val prevZ = zoomAnim.value.coerceAtLeast(0.1f)
    val ratio = clampedZ / prevZ
    val (tx, ty) =
      if (clampedZ <= 1.01f) 0f to 0f
      else clampPan((panXAnim.value - anchorX) * ratio + anchorX, (panYAnim.value - anchorY) * ratio + anchorY, clampedZ)
    val spec = spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    scope.launch { zoomAnim.animateTo(clampedZ, spec) }
    scope.launch { panXAnim.animateTo(tx, spec) }
    scope.launch { panYAnim.animateTo(ty, spec) }
  }

  Column(
    modifier =
      modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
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
            if (isCropMode) strings.cropButtonLabel
            else if (thermalPreview) strings.thermalPreviewLabel
            else
              when (document.type) {
                DocumentType.PDF -> strings.pdfRendererBadge
                DocumentType.IMAGE -> strings.imagePreviewBadge
                DocumentType.TEXT -> strings.rtlRasterPreviewBadge
              }
          StatusPill(
            text = badgeText,
            contentColor =
              if (thermalPreview || isCropMode) MaterialTheme.colorScheme.primary
              else statusColors.info,
            containerColor =
              if (thermalPreview || isCropMode) MaterialTheme.colorScheme.primaryContainer
              else statusColors.infoContainer,
            showDot = thermalPreview || isCropMode,
          )
          if (activeBmp != null && !isCropMode) {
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

    // Recessed blueprint viewport with phosphor corner marks, smooth 5x zoom, & Crop Mode overlay
    val viewportColor = if (statusColors.isDark) Color(0xCC0A0D0C) else statusColors.glassSurface
    val cornerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)

    Surface(
      modifier = Modifier.fillMaxWidth().weight(1f),
      shape = RoundedCornerShape(26.dp),
      color = viewportColor,
      border =
        BorderStroke(
          1.dp,
          if (isCropMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
          else if (statusColors.isDark) statusColors.glassSpecular
          else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(14.dp)
            .onSizeChanged { viewportSize = it }
            .then(
              if (!isCropMode) {
                Modifier
                  .pointerInput(document.uriString, previewState.pageIndex) {
                    detectTapGestures(
                      onDoubleTap = { tapOffset ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (zoomAnim.value > 1.25f) {
                          animateZoomTo(1f)
                        } else {
                          val anchorX = tapOffset.x - viewportSize.width / 2f
                          val anchorY = tapOffset.y - viewportSize.height / 2f
                          animateZoomTo(DOUBLE_TAP_ZOOM, anchorX, anchorY)
                        }
                      }
                    )
                  }
                  .pointerInput(document.uriString, previewState.pageIndex) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                      val prevZ = zoomAnim.value
                      val nextZ = (prevZ * zoom).coerceIn(0.88f, MAX_PREVIEW_ZOOM)
                      val ratio = nextZ / prevZ.coerceAtLeast(0.01f)
                      val cx = centroid.x - viewportSize.width / 2f
                      val cy = centroid.y - viewportSize.height / 2f
                      val rawX = (panXAnim.value - cx) * ratio + cx + pan.x
                      val rawY = (panYAnim.value - cy) * ratio + cy + pan.y
                      val (clampedX, clampedY) = clampPan(rawX, rawY, nextZ, rubberPad = 28f)
                      scope.launch { zoomAnim.snapTo(nextZ) }
                      scope.launch { panXAnim.snapTo(clampedX) }
                      scope.launch { panYAnim.snapTo(clampedY) }
                    }
                  }
                  .pointerInput(document.uriString, previewState.pageIndex) {
                    awaitEachGesture {
                      while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.changes.none { it.pressed }) {
                          // Spring snap-back below 1x or past real viewport edges on finger release
                          val targetZ = zoomAnim.value.coerceIn(1f, MAX_PREVIEW_ZOOM)
                          val (tightX, tightY) = clampPan(panXAnim.value, panYAnim.value, targetZ, rubberPad = 0f)
                          val spec = spring<Float>(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow)
                          if (zoomAnim.value != targetZ) {
                            scope.launch { zoomAnim.animateTo(targetZ, spec) }
                          }
                          if (panXAnim.value != tightX) {
                            scope.launch { panXAnim.animateTo(tightX, spec) }
                          }
                          if (panYAnim.value != tightY) {
                            scope.launch { panYAnim.animateTo(tightY, spec) }
                          }
                          break
                        }
                      }
                    }
                  }
              } else Modifier
            ),
        contentAlignment = Alignment.Center,
      ) {
        if (!isCropMode) {
          Canvas(modifier = Modifier.matchParentSize()) {
            val len = 14.dp.toPx()
            val sw = 1.4.dp.toPx()
            val w = size.width
            val h = size.height
            drawLine(cornerColor, Offset(0f, len), Offset(0f, 0f), sw)
            drawLine(cornerColor, Offset(0f, 0f), Offset(len, 0f), sw)
            drawLine(cornerColor, Offset(w - len, 0f), Offset(w, 0f), sw)
            drawLine(cornerColor, Offset(w, 0f), Offset(w, len), sw)
            drawLine(cornerColor, Offset(0f, h - len), Offset(0f, h), sw)
            drawLine(cornerColor, Offset(0f, h), Offset(len, h), sw)
            drawLine(cornerColor, Offset(w - len, h), Offset(w, h), sw)
            drawLine(cornerColor, Offset(w, h - len), Offset(w, h), sw)
          }
        }

        when {
          isCropMode -> {
            val cropBmp = previewState.cropBaseBitmap ?: previewState.bitmap
            if (previewState.isCropBaseLoading && previewState.cropBaseBitmap == null) {
              CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            } else if (cropBmp != null) {
              InteractiveCropOverlay(
                bitmap = cropBmp,
                cropRect = draftCrop,
                onCropChange = { draftCrop = it },
                modifier = Modifier.fillMaxSize(),
              )
            }
          }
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
            AnimatedContent(
              targetState = previewState.pageIndex to bmp,
              transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
              label = "preview_page_crossfade",
            ) { (_, targetBmp) ->
              Column(
                modifier = Modifier.verticalScroll(rememberScrollState(), enabled = !isZoomed),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Box(
                  modifier =
                    Modifier.onSizeChanged { imageSize = it }
                      .shadow(16.dp, RoundedCornerShape(8.dp))
                      .clip(RoundedCornerShape(8.dp))
                      .background(Color.White)
                      .graphicsLayer {
                        scaleX = zoomAnim.value
                        scaleY = zoomAnim.value
                        translationX = panXAnim.value
                        translationY = panYAnim.value
                      },
                ) {
                  Image(
                    bitmap = targetBmp.asImageBitmap(),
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
                    text = strings.widthHeightPx(targetBmp.width, targetBmp.height),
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
    }

    // Horizontal multi-page thumbnail strip (auto-shown when document has > 1 page)
    AnimatedVisibility(
      visible = document.pageCount > 1 && !isCropMode,
      enter = fadeIn() + expandVertically(spring(dampingRatio = 0.85f, stiffness = 360f)),
      exit = fadeOut() + shrinkVertically(spring(dampingRatio = 0.85f, stiffness = 360f)),
    ) {
      PreviewThumbnailStrip(
        pageCount = document.pageCount,
        currentPage = previewState.pageIndex,
        thumbnails = previewState.thumbnails,
        onRequestThumbnail = onRequestThumbnail,
        onSelectPage = onChangePage,
      )
    }

    // Quick Paper-Edit Pill Row OR Crop Mode Action Bar
    AnimatedContent(
      targetState = isCropMode,
      transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
      label = "preview_toolbar_mode",
    ) { cropping ->
      if (cropping) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              isCropMode = false
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.height(48.dp).testTag("preview_crop_cancel_button"),
          ) {
            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.cancel, maxLines = 1)
          }
          FilledTonalButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              draftCrop = CropRect()
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.height(48.dp).testTag("preview_crop_reset_button"),
          ) {
            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.resetCropLabel, maxLines = 1)
          }
          Button(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              onUpdatePageEdit(false) {
                it.copy(
                  cropLeft = draftCrop.left,
                  cropTop = draftCrop.top,
                  cropRight = draftCrop.right,
                  cropBottom = draftCrop.bottom,
                )
              }
              isCropMode = false
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f).height(48.dp).testTag("preview_crop_apply_button"),
          ) {
            Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings.applyCropLabel, maxLines = 1)
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = pageEdit.hasCrop,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              animateZoomTo(1f)
              draftCrop =
                CropRect(
                  left = pageEdit.cropLeft,
                  top = pageEdit.cropTop,
                  right = pageEdit.cropRight,
                  bottom = pageEdit.cropBottom,
                )
              isCropMode = true
              onLoadCropBase()
            },
            label = {
              Text(
                if (pageEdit.hasCrop) "${strings.cropButtonLabel} •" else strings.cropButtonLabel,
                maxLines = 1,
              )
            },
            leadingIcon = {
              Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.height(48.dp).testTag("preview_crop_toggle_button"),
          )
          FilledTonalButton(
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
            modifier = Modifier.height(48.dp).testTag("preview_thermal_toggle_button"),
          )
          FilterChip(
            selected = pageEdit.rotationDegrees != 0,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onRotate90()
            },
            label = {
              Text(if (pageEdit.rotationDegrees == 0) strings.rotate90Label else "${pageEdit.rotationDegrees}°")
            },
            leadingIcon = {
              Icon(
                Icons.AutoMirrored.Outlined.RotateRight,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.height(48.dp).testTag("preview_quick_rotate_button"),
          )
          FilterChip(
            selected = pageEdit.invertColors,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onUpdatePageEdit(false) { it.copy(invertColors = !it.invertColors) }
            },
            label = { Text(strings.invertColorsLabel) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.height(48.dp).testTag("preview_quick_invert_button"),
          )
          FilterChip(
            selected = pageEdit.showBorder,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onUpdatePageEdit(false) { it.copy(showBorder = !it.showBorder) }
            },
            label = { Text(strings.showBorderLabel) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.height(48.dp).testTag("preview_quick_border_button"),
          )
          FilterChip(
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
      }
    }

    // Floating Frosted Glass Pill Pagination (with tappable Jump-to-Page) + 5x Zoom Toolbar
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onChangePage(previewState.pageIndex - 1)
            },
            enabled = previewState.pageIndex > 0 && !isCropMode,
            modifier = Modifier.testTag("preview_prev_page_button"),
          ) {
            Icon(
              Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
              contentDescription = stringResource(R.string.cd_page_prev),
            )
          }
          Box(
            modifier =
              Modifier.heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                  enabled = document.pageCount > 1 && !isCropMode,
                  role = Role.Button,
                  onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showJumpDialog = true
                  },
                )
                .testTag("preview_page_jump_button")
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = strings.pageIndicator(previewState.pageIndex + 1, document.pageCount),
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
            )
          }
          IconButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onChangePage(previewState.pageIndex + 1)
            },
            enabled = previewState.pageIndex + 1 < document.pageCount && !isCropMode,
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
              animateZoomTo(zoomAnim.value - 0.5f)
            },
            enabled = !isCropMode && zoomAnim.value > 1.01f,
            modifier = Modifier.testTag("preview_zoom_out_button"),
          ) {
            Icon(Icons.Outlined.ZoomOut, contentDescription = stringResource(R.string.cd_zoom_out))
          }
          Box(
            modifier =
              Modifier.heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                  enabled = !isCropMode,
                  onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    animateZoomTo(1f)
                  },
                )
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${(zoomAnim.value * 100).toInt()}%",
              style = MonoDataStyle,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          IconButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              animateZoomTo(zoomAnim.value + 0.5f)
            },
            enabled = !isCropMode && zoomAnim.value < MAX_PREVIEW_ZOOM - 0.01f,
            modifier = Modifier.testTag("preview_zoom_in_button"),
          ) {
            Icon(Icons.Outlined.ZoomIn, contentDescription = stringResource(R.string.cd_zoom_in))
          }
          if (isZoomed && !isCropMode) {
            IconButton(
              onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                animateZoomTo(1f)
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
      enabled = !isCropMode,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().height(50.dp).testTag("preview_go_settings_button"),
    ) {
      Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(strings.goToPrintSettings)
    }
  }

  if (showJumpDialog && document != null) {
    JumpToPageDialog(
      strings = strings,
      totalPages = document.pageCount,
      currentPage = previewState.pageIndex,
      onJump = onChangePage,
      onDismiss = { showJumpDialog = false },
    )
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
