package com.example.presentation

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AppStrings
import com.example.domain.PrintJobProgress
import com.example.domain.PrintStage
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import kotlin.math.PI
import kotlin.math.sin

/**
 * Hardware-authentic USB OTG paper transfer visualizer displayed on PrintStatusScreen
 * when a print job is active or has finished. Moves the real rendered page preview Bitmap
 * along the USB cable path from the phone node into the printer intake slot in both
 * RTL (Persian) and LTR (English) layouts, faithfully reflecting real PrintStage outcomes.
 */
@Composable
fun OtgPaperTransferVisualizer(
  strings: AppStrings,
  progress: PrintJobProgress,
  previewBitmap: Bitmap?,
  printerLabel: String,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val density = LocalDensity.current

  val isPreparing =
    progress.stage == PrintStage.VALIDATING ||
      progress.stage == PrintStage.OPENING_USB ||
      progress.stage == PrintStage.RENDERING ||
      progress.stage == PrintStage.ENCODING
  val isTransferring = progress.stage == PrintStage.TRANSFERRING
  val isFinalizing = progress.stage == PrintStage.FINALIZING
  val isCompleted = progress.stage == PrintStage.COMPLETED
  val isCancelled = progress.stage == PrintStage.CANCELLED
  val isError = progress.stage == PrintStage.FAILED || progress.stage == PrintStage.INCOMPATIBLE

  val accentColor =
    when {
      isError -> statusColors.error
      isCancelled -> statusColors.warning
      isTransferring || isFinalizing || isCompleted -> statusColors.ready
      else -> statusColors.info
    }

  val infinite = rememberInfiniteTransition(label = "otg_transfer_loop")

  // Continuous sheet travel cycle (0f -> 1f) during real USB byte transfer
  val transferCycle by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1380, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "sheet_travel_cycle",
    )

  // Glowing USB packet pulse stream along the cable
  val pulsePhase by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = if (isTransferring) 820 else 1450, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "usb_cable_pulse",
    )

  // Subtle idle bob while validating/preparing
  val bobPhase by
    infinite.animateFloat(
      initialValue = -1f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "sheet_prepare_bob",
    )

  // Smooth spring-driven state for terminal/non-looping stages
  val settledT = remember { Animatable(0.08f) }
  val shakeOffset = remember { Animatable(0f) }
  val completeFlash = remember { Animatable(0f) }

  LaunchedEffect(progress.stage) {
    when (progress.stage) {
      PrintStage.VALIDATING, PrintStage.OPENING_USB -> {
        settledT.animateTo(0.07f, spring(dampingRatio = 0.85f, stiffness = 360f))
        completeFlash.snapTo(0f)
      }
      PrintStage.RENDERING, PrintStage.ENCODING -> {
        settledT.animateTo(0.14f, spring(dampingRatio = 0.82f, stiffness = 340f))
        completeFlash.snapTo(0f)
      }
      PrintStage.TRANSFERRING -> {
        completeFlash.snapTo(0f)
        shakeOffset.snapTo(0f)
      }
      PrintStage.FINALIZING -> {
        settledT.animateTo(0.91f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
      }
      PrintStage.COMPLETED -> {
        settledT.animateTo(1.0f, tween(durationMillis = 360, easing = FastOutSlowInEasing))
        completeFlash.snapTo(1f)
        completeFlash.animateTo(0f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
      }
      PrintStage.CANCELLED -> {
        settledT.animateTo(0.24f, spring(dampingRatio = 0.78f, stiffness = 280f))
      }
      PrintStage.FAILED, PrintStage.INCOMPATIBLE -> {
        settledT.animateTo(0.40f, spring(dampingRatio = 0.75f, stiffness = 300f))
        shakeOffset.snapTo(0f)
        for (target in listOf(-10f, 9f, -6f, 4f, 0f)) {
          shakeOffset.animateTo(target, tween(durationMillis = 55, easing = LinearEasing))
        }
      }
      PrintStage.IDLE -> {
        settledT.snapTo(0f)
        completeFlash.snapTo(0f)
      }
    }
  }

  val paperT = if (isTransferring) transferCycle else settledT.value

  // LED blink intensity based on real stage
  val ledAlpha =
    when {
      isCompleted -> 1f
      isError -> 1f
      isCancelled -> 0.25f
      isTransferring -> 0.45f + 0.55f * (0.5f + 0.5f * sin(pulsePhase * 2f * PI.toFloat()))
      isPreparing || isFinalizing -> 0.4f + 0.6f * (0.5f + 0.5f * sin(bobPhase * PI.toFloat()))
      else -> 0.2f
    }

  val safeBitmap =
    remember(previewBitmap) {
      if (previewBitmap != null && !previewBitmap.isRecycled) previewBitmap else null
    }

  OutlinedSurfaceCard(
    borderColor = accentColor.copy(alpha = if (statusColors.isDark) 0.42f else 0.34f),
    modifier =
      modifier
        .testTag("otg_transfer_visualizer")
        .semantics { contentDescription = strings.transferAnimContentDesc },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Compact telemetry header
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PulsingStatusDot(
            color = accentColor,
            pulse = isPreparing || isTransferring || isFinalizing,
          )
          Text(
            text = strings.transferAnimTitle,
            style = MonoDataStyle.copy(fontSize = 11.sp),
            color = accentColor,
          )
        }
        if (progress.totalPages > 0) {
          Surface(
            shape = RoundedCornerShape(50),
            color = accentColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = "${progress.currentPage.coerceAtLeast(1)}/${progress.totalPages}",
              style = MonoDataStyle.copy(fontSize = 11.sp),
              color = accentColor,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
        }
      }

      // Main animated transfer stage
      BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().height(126.dp),
      ) {
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }
        val nodeCenterOffsetPx = with(density) { 32.dp.toPx() }
        val sheetW = 44.dp
        val sheetH = 58.dp
        val sheetWPx = with(density) { sheetW.toPx() }
        val sheetHPx = with(density) { sheetH.toPx() }
        val bobPx = with(density) { 3.dp.toPx() }
        val archPx = with(density) { 10.dp.toPx() }

        // Physical X coordinates always align with RTL/LTR Row placement of Phone & Printer
        val startX = if (isRtl) boxW - nodeCenterOffsetPx else nodeCenterOffsetPx
        val endX = if (isRtl) nodeCenterOffsetPx else boxW - nodeCenterOffsetPx
        val cableY = boxH * 0.44f
        val cableMinX = minOf(startX, endX)
        val cableMaxX = maxOf(startX, endX)

        // Draw USB cable, collars, active pulses, and printer intake glow
        Canvas(modifier = Modifier.fillMaxSize()) {
          // Soft ambient phosphor glow behind the cable mid-section
          val midX = (startX + endX) / 2f
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = if (isTransferring) 0.22f else 0.10f), Color.Transparent),
                center = Offset(midX, cableY),
                radius = (cableMaxX - cableMinX) * 0.55f,
              ),
            radius = (cableMaxX - cableMinX) * 0.55f,
            center = Offset(midX, cableY),
          )

          // Slight downward graceful cable arc
          val cablePath =
            Path().apply {
              moveTo(startX, cableY)
              quadraticTo(midX, cableY + archPx * 1.4f, endX, cableY)
            }

          // Recessed cable shadow/track
          drawPath(
            path = cablePath,
            color = if (statusColors.isDark) Color(0xFF1F2B24) else Color(0xFFD5DFDA),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
          )

          // Active inner bus line (dashed when preparing, solid when transferring/done)
          val pathEffect =
            if (isPreparing) PathEffect.dashPathEffect(floatArrayOf(14f, 10f), -pulsePhase * 48f)
            else null
          drawPath(
            path = cablePath,
            color = accentColor.copy(alpha = if (isCancelled || isError) 0.7f else 0.85f),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = pathEffect),
          )

          // Helper evaluating quadratic bezier point along the cable
          fun cablePoint(u: Float): Offset {
            val t = u.coerceIn(0f, 1f)
            val inv = 1f - t
            val x = inv * inv * startX + 2f * inv * t * midX + t * t * endX
            val y = inv * inv * cableY + 2f * inv * t * (cableY + archPx * 1.4f) + t * t * cableY
            return Offset(x, y)
          }

          // Animated glowing USB data packets racing from phone to printer
          if (isPreparing || isTransferring || isFinalizing) {
            val count = if (isTransferring) 3 else 2
            for (i in 0 until count) {
              val u = (pulsePhase + i.toFloat() / count) % 1f
              val p = cablePoint(u)
              drawCircle(
                color = accentColor.copy(alpha = 0.28f),
                radius = 9.dp.toPx(),
                center = p,
              )
              drawCircle(
                color = accentColor,
                radius = 3.5.dp.toPx(),
                center = p,
              )
            }
          }

          // Completion halo burst around printer slot
          if (completeFlash.value > 0.01f) {
            val flashRadius = 26.dp.toPx() + (1f - completeFlash.value) * 28.dp.toPx()
            drawCircle(
              color = statusColors.ready.copy(alpha = completeFlash.value * 0.45f),
              radius = flashRadius,
              center = Offset(endX, cableY),
            )
          }

          // Compact USB-C / OTG collar caps hugging the Phone & Printer edges
          val collarOffset = 28.dp.toPx()
          val leftCollarX = cableMinX + collarOffset - 4.dp.toPx()
          val rightCollarX = cableMaxX - collarOffset - 4.dp.toPx()
          val collarColor = if (statusColors.isDark) Color(0xFF2B3530) else Color(0xFF5D6B64)
          drawRoundRect(
            color = collarColor,
            topLeft = Offset(leftCollarX, cableY - 4.dp.toPx()),
            size = Size(8.dp.toPx(), 10.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
          drawRoundRect(
            color = collarColor,
            topLeft = Offset(rightCollarX, cableY - 4.dp.toPx()),
            size = Size(8.dp.toPx(), 10.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }

        // Source Phone node (start side: left in LTR, right in RTL)
        Column(
          modifier =
            Modifier.align(Alignment.CenterStart)
              .width(64.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            modifier = Modifier.size(54.dp),
            shape = RoundedCornerShape(16.dp),
            color = statusColors.glassElevated,
            border =
              BorderStroke(
                1.dp,
                if (statusColors.isDark) statusColors.glassSpecular else MaterialTheme.colorScheme.outlineVariant,
              ),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Outlined.Smartphone,
                contentDescription = strings.transferSourcePhone,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp),
              )
            }
          }
          Text(
            text = strings.transferSourcePhone,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
        }

        // Destination OTG Printer node (end side: right in LTR, left in RTL)
        Column(
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .width(68.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(modifier = Modifier.size(56.dp)) {
            Surface(
              modifier = Modifier.fillMaxSize(),
              shape = RoundedCornerShape(17.dp),
              color =
                if (isCompleted) statusColors.readyContainer
                else if (isError) statusColors.errorContainer
                else statusColors.glassElevated,
              border =
                BorderStroke(
                  1.4.dp,
                  accentColor.copy(alpha = if (isTransferring || isCompleted || isError) 0.72f else 0.35f),
                ),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector =
                    when {
                      isCompleted -> Icons.Outlined.CheckCircle
                      isError -> Icons.Outlined.ErrorOutline
                      isCancelled -> Icons.Outlined.Cancel
                      else -> Icons.Outlined.Print
                    },
                  contentDescription = printerLabel,
                  tint = accentColor,
                  modifier = Modifier.size(26.dp),
                )
              }
            }
            // Tiny hardware status LED indicator
            Box(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .offset(x = (-5).dp, y = 5.dp)
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(accentColor.copy(alpha = ledAlpha)),
            )
          }
          Text(
            text = printerLabel,
            style = MonoDataStyle.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
        }

        // Traveling Real Page Preview Bitmap sliding along the USB cable path
        val travelStartCenterX = if (isRtl) boxW - nodeCenterOffsetPx * 1.45f else nodeCenterOffsetPx * 1.45f
        val travelEndCenterX = if (isRtl) nodeCenterOffsetPx * 1.15f else boxW - nodeCenterOffsetPx * 1.15f
        val currentCenterX = travelStartCenterX + (travelEndCenterX - travelStartCenterX) * paperT
        val arcLift = sin(paperT * PI.toFloat())
        val baseCenterY = cableY - with(density) { 4.dp.toPx() } + archPx * 0.45f * arcLift
        val bobOffset = if (isPreparing) bobPhase * bobPx else 0f

        val sheetScale =
          when {
            isCompleted -> 0.42f
            isFinalizing -> 0.62f
            isTransferring && paperT > 0.72f -> 1f - ((paperT - 0.72f) / 0.28f) * 0.48f
            isTransferring && paperT < 0.14f -> 0.76f + (paperT / 0.14f) * 0.24f
            isPreparing -> 0.94f
            else -> 0.92f
          }
        val sheetAlpha =
          when {
            isCompleted -> 0f
            isTransferring && paperT > 0.80f -> (1f - (paperT - 0.80f) / 0.20f).coerceIn(0f, 1f)
            isTransferring && paperT < 0.10f -> (paperT / 0.10f).coerceIn(0f, 1f)
            isCancelled -> 0.78f
            else -> 1f
          }
        val tiltSign = if (isRtl) -1f else 1f
        val sheetRotation =
          if (isTransferring) tiltSign * 7f * sin(paperT * PI.toFloat())
          else if (isError) tiltSign * -6f
          else 0f

        val sheetTranslationX = currentCenterX - sheetWPx / 2f + shakeOffset.value
        val sheetTranslationY = baseCenterY - sheetHPx / 2f + bobOffset

        if (sheetAlpha > 0.01f) {
          Surface(
            modifier =
              Modifier.align(Alignment.TopStart)
                .size(width = sheetW, height = sheetH)
                .graphicsLayer {
                  translationX = sheetTranslationX
                  translationY = sheetTranslationY
                  scaleX = sheetScale
                  scaleY = sheetScale
                  rotationZ = sheetRotation
                  alpha = sheetAlpha
                }
                .shadow(
                  elevation = if (isTransferring) 10.dp else 6.dp,
                  shape = RoundedCornerShape(7.dp),
                  ambientColor = accentColor.copy(alpha = 0.5f),
                  spotColor = accentColor.copy(alpha = 0.6f),
                ),
            shape = RoundedCornerShape(7.dp),
            color = Color.White,
            border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.85f)),
          ) {
            Box(modifier = Modifier.fillMaxSize()) {
              if (safeBitmap != null) {
                Image(
                  bitmap = safeBitmap.asImageBitmap(),
                  contentDescription = strings.transferAnimContentDesc,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                // Minimal glass paper fallback when no preview Bitmap was rendered prior to printing
                Column(
                  modifier = Modifier.fillMaxSize().padding(6.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = Color(0xFF1F2937),
                    modifier = Modifier.size(16.dp),
                  )
                  repeat(4) { idx ->
                    Box(
                      modifier =
                        Modifier.fillMaxWidth(if (idx == 3) 0.65f else 0.9f)
                          .height(2.5.dp)
                          .clip(RoundedCornerShape(2.dp))
                          .background(Color(0xFFCBD5E1))
                    )
                  }
                }
              }

              // Crisp phosphor scanline shimmer while entering the printer
              if (isTransferring || isFinalizing) {
                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(3.dp)
                      .align(Alignment.TopCenter)
                      .graphicsLayer {
                        translationY = (pulsePhase * with(density) { sheetH.toPx() })
                      }
                      .background(accentColor.copy(alpha = 0.72f))
                )
              }
            }
          }
        }
      }
    }
  }
}
