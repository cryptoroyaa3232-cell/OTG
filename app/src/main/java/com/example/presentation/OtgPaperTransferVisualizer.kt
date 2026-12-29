package com.example.presentation

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.UsbOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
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
import com.example.domain.UsbDeviceInfo
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import kotlin.math.PI
import kotlin.math.sin

/**
 * Unified always-visible USB OTG cable & printer telemetry card on PrintStatusScreen.
 * Shows live honest connection state (luminous cable scan sweep + soft breathing LED),
 * embeds the expandable real printer info drawer, and animates the real rendered page
 * preview Bitmap traveling over the USB cable whenever a job is active or finished.
 */
@Composable
fun OtgPaperTransferVisualizer(
  strings: AppStrings,
  progress: PrintJobProgress,
  previewBitmap: Bitmap?,
  printerLabel: String,
  modifier: Modifier = Modifier,
  activeDevice: UsbDeviceInfo? = null,
  onOpenDevices: (() -> Unit)? = null,
  onRequestPermission: ((UsbDeviceInfo) -> Unit)? = null,
) {
  val statusColors = LocalStatusColors.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val density = LocalDensity.current

  val isJobIdle = progress.stage == PrintStage.IDLE
  val isPreparing =
    progress.stage == PrintStage.VALIDATING ||
      progress.stage == PrintStage.OPENING_USB ||
      progress.stage == PrintStage.RENDERING ||
      progress.stage == PrintStage.ENCODING
  val isTransferring = progress.stage == PrintStage.TRANSFERRING
  val isFinalizing = progress.stage == PrintStage.FINALIZING
  val isCompleted = progress.stage == PrintStage.COMPLETED
  val isCancelled = progress.stage == PrintStage.CANCELLED
  val isJobError = progress.stage == PrintStage.FAILED || progress.stage == PrintStage.INCOMPATIBLE

  // Derive honest idle cable posture strictly from real activeDevice metadata
  val isDisconnected = activeDevice == null
  val isDeviceIncompatible = activeDevice != null && !activeDevice.isCompatible
  val isNeedsPermission = activeDevice != null && activeDevice.isCompatible && !activeDevice.hasPermission
  val isDeviceReady = activeDevice != null && activeDevice.isCompatible && activeDevice.hasPermission

  val targetAccent =
    when {
      isJobError -> statusColors.error
      isCancelled -> statusColors.warning
      isTransferring || isFinalizing || isCompleted -> statusColors.ready
      isPreparing -> statusColors.info
      // Idle real hardware states
      isDeviceIncompatible -> statusColors.error
      isNeedsPermission -> statusColors.warning
      isDeviceReady -> statusColors.ready
      else -> statusColors.info
    }
  val accentColor by
    animateColorAsState(
      targetValue = targetAccent,
      animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
      label = "otg_accent_color",
    )

  val headerPillText =
    when {
      isTransferring || isFinalizing -> strings.connected
      isCompleted -> strings.outcomeSucceeded
      isJobError -> strings.outcomeFailed
      isCancelled -> strings.outcomeCancelled
      isPreparing -> strings.stageValidating
      isDeviceIncompatible -> strings.otgCableIncompatible
      isNeedsPermission -> strings.otgCableNeedsPermission
      isDeviceReady -> strings.otgCableReady
      else -> strings.otgCableDisconnected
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

  // Luminous cable scan sweep gliding smoothly from phone toward printer
  val cableScanPhase by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation =
            tween(
              durationMillis = if (isTransferring) 860 else if (isDeviceReady || isPreparing) 1650 else 2400,
              easing = LinearEasing,
            ),
          repeatMode = RepeatMode.Restart,
        ),
      label = "usb_cable_scan",
    )

  // Soft breathing LED & subtle preparing bob
  val breathPhase by
    infinite.animateFloat(
      initialValue = -1f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = if (isTransferring) 700 else 1300, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "led_breath",
    )

  // Spring-driven state for sheet position & terminal feedback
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
  val ledAlpha =
    when {
      isDisconnected && isJobIdle -> 0.22f
      isJobError || isDeviceIncompatible -> 0.55f + 0.45f * (0.5f + 0.5f * breathPhase)
      isCancelled -> 0.30f
      isCompleted -> 1f
      else -> 0.42f + 0.58f * (0.5f + 0.5f * breathPhase)
    }

  val safeBitmap =
    remember(previewBitmap) {
      if (previewBitmap != null && !previewBitmap.isRecycled) previewBitmap else null
    }

  val effectivePrinterLabel =
    activeDevice?.productName?.takeIf { it.isNotBlank() }
      ?: printerLabel.takeIf { it.isNotBlank() }
      ?: strings.transferDefaultPrinter

  OutlinedSurfaceCard(
    borderColor = accentColor.copy(alpha = if (statusColors.isDark) 0.42f else 0.34f),
    modifier =
      modifier
        .testTag("otg_transfer_visualizer")
        .semantics { contentDescription = strings.transferAnimContentDesc },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Compact telemetry header with animated live pill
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
            pulse = isPreparing || isTransferring || isFinalizing || isDeviceReady || isNeedsPermission,
          )
          Text(
            text = strings.transferAnimTitle,
            style = MonoDataStyle.copy(fontSize = 11.sp),
            color = accentColor,
          )
        }
        if (progress.totalPages > 0 && !isJobIdle) {
          Surface(
            shape = RoundedCornerShape(50),
            color = accentColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = "${progress.currentPage.coerceAtLeast(1)}/${progress.totalPages}",
              style = MonoDataStyle.copy(fontSize = 11.sp),
              color = accentColor,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        } else {
          Surface(
            shape = RoundedCornerShape(50),
            color = accentColor.copy(alpha = 0.14f),
            border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.28f)),
          ) {
            Text(
              text = headerPillText,
              style = MaterialTheme.typography.labelSmall,
              color = accentColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            )
          }
        }
      }

      // Main animated USB OTG cable stage
      BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().height(114.dp),
      ) {
        val boxW = with(density) { maxWidth.toPx() }
        val boxH = with(density) { maxHeight.toPx() }
        val nodeCenterOffsetPx = with(density) { 32.dp.toPx() }
        val sheetW = 42.dp
        val sheetH = 54.dp
        val sheetWPx = with(density) { sheetW.toPx() }
        val sheetHPx = with(density) { sheetH.toPx() }
        val bobPx = with(density) { 3.dp.toPx() }
        val archPx = with(density) { 10.dp.toPx() }

        val startX = if (isRtl) boxW - nodeCenterOffsetPx else nodeCenterOffsetPx
        val endX = if (isRtl) nodeCenterOffsetPx else boxW - nodeCenterOffsetPx
        val cableY = boxH * 0.44f
        val cableMinX = minOf(startX, endX)
        val cableMaxX = maxOf(startX, endX)

        Canvas(modifier = Modifier.fillMaxSize()) {
          val midX = (startX + endX) / 2f
          val cableSpan = (cableMaxX - cableMinX).coerceAtLeast(1f)

          // Ambient glow wash behind the cable arc
          val glowAlpha =
            when {
              isTransferring -> 0.24f
              isDeviceReady && isJobIdle -> 0.14f
              isDisconnected && isJobIdle -> 0.05f
              else -> 0.10f
            }
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = glowAlpha), Color.Transparent),
                center = Offset(midX, cableY),
                radius = cableSpan * 0.56f,
              ),
            radius = cableSpan * 0.56f,
            center = Offset(midX, cableY),
          )

          val cablePath =
            Path().apply {
              moveTo(startX, cableY)
              quadraticTo(midX, cableY + archPx * 1.4f, endX, cableY)
            }

          // Recessed cable jacket track
          drawPath(
            path = cablePath,
            color = if (statusColors.isDark) Color(0xFF1F2B24) else Color(0xFFD5DFDA),
            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
          )

          // Core bus line: dashed when disconnected/preparing/awaiting permission, solid otherwise
          val useDash = isPreparing || (isJobIdle && (isDisconnected || isNeedsPermission))
          val pathEffect =
            if (useDash) {
              val dashPhase = if (isDisconnected && isJobIdle) 0f else -cableScanPhase * 48f
              PathEffect.dashPathEffect(floatArrayOf(14f, 10f), dashPhase)
            } else null

          drawPath(
            path = cablePath,
            color = accentColor.copy(alpha = if (isDisconnected && isJobIdle) 0.35f else 0.78f),
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = pathEffect),
          )

          fun cablePoint(u: Float): Offset {
            val t = u.coerceIn(0f, 1f)
            val inv = 1f - t
            val x = inv * inv * startX + 2f * inv * t * midX + t * t * endX
            val y = inv * inv * cableY + 2f * inv * t * (cableY + archPx * 1.4f) + t * t * cableY
            return Offset(x, y)
          }

          // Luminous cable scan sweep (soft glowing beam gliding from phone to printer)
          val showScanSweep =
            isTransferring || isPreparing || isFinalizing || (isJobIdle && (isDeviceReady || isNeedsPermission))
          if (showScanSweep) {
            val beamHead = cablePoint(cableScanPhase)
            val beamRadius = if (isTransferring) 22.dp.toPx() else 18.dp.toPx()
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(accentColor.copy(alpha = if (isTransferring) 0.65f else 0.42f), Color.Transparent),
                  center = beamHead,
                  radius = beamRadius,
                ),
              radius = beamRadius,
              center = beamHead,
            )
            // Crisp traveling light core
            val packetCount = if (isTransferring) 3 else 1
            for (i in 0 until packetCount) {
              val u = (cableScanPhase + i.toFloat() / packetCount) % 1f
              val p = cablePoint(u)
              drawCircle(
                color = accentColor.copy(alpha = 0.28f),
                radius = if (isTransferring) 8.dp.toPx() else 6.dp.toPx(),
                center = p,
              )
              drawCircle(
                color = if (statusColors.isDark) Color.White.copy(alpha = 0.92f) else accentColor,
                radius = 2.8.dp.toPx(),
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

          // USB-C / OTG collar caps hugging Phone & Printer nodes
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

        // Source Phone node
        Column(
          modifier = Modifier.align(Alignment.CenterStart).width(64.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Surface(
            modifier = Modifier.size(52.dp),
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
                modifier = Modifier.size(25.dp),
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

        // Destination OTG Printer node with breathing hardware LED
        Column(
          modifier = Modifier.align(Alignment.CenterEnd).width(70.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Box(modifier = Modifier.size(54.dp)) {
            Surface(
              modifier = Modifier.fillMaxSize(),
              shape = RoundedCornerShape(17.dp),
              color =
                when {
                  isCompleted -> statusColors.readyContainer
                  isJobError || (isJobIdle && isDeviceIncompatible) -> statusColors.errorContainer
                  isJobIdle && isNeedsPermission -> statusColors.warningContainer
                  else -> statusColors.glassElevated
                },
              border =
                BorderStroke(
                  1.4.dp,
                  accentColor.copy(alpha = if (isDisconnected && isJobIdle) 0.30f else 0.72f),
                ),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector =
                    when {
                      isCompleted -> Icons.Outlined.CheckCircle
                      isJobError || (isJobIdle && isDeviceIncompatible) -> Icons.Outlined.ErrorOutline
                      isCancelled -> Icons.Outlined.Cancel
                      isJobIdle && isDisconnected -> Icons.Outlined.UsbOff
                      isJobIdle && isNeedsPermission -> Icons.Outlined.LockOpen
                      else -> Icons.Outlined.Print
                    },
                  contentDescription = effectivePrinterLabel,
                  tint = accentColor,
                  modifier = Modifier.size(25.dp),
                )
              }
            }
            // Soft breathing LED halo + diode
            Box(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .offset(x = (-4).dp, y = 4.dp)
                  .size(11.dp),
              contentAlignment = Alignment.Center,
            ) {
              if (!(isDisconnected && isJobIdle)) {
                Box(
                  modifier =
                    Modifier.size(11.dp)
                      .clip(CircleShape)
                      .background(accentColor.copy(alpha = ledAlpha * 0.32f)),
                )
              }
              Box(
                modifier =
                  Modifier.size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = ledAlpha)),
              )
            }
          }
          Text(
            text = if (isDisconnected && isJobIdle) strings.disconnected else effectivePrinterLabel,
            style = MonoDataStyle.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
        }

        // Traveling real page preview sheet (only visible once a print job starts)
        if (!isJobIdle) {
          val travelStartCenterX = if (isRtl) boxW - nodeCenterOffsetPx * 1.45f else nodeCenterOffsetPx * 1.45f
          val travelEndCenterX = if (isRtl) nodeCenterOffsetPx * 1.15f else boxW - nodeCenterOffsetPx * 1.15f
          val currentCenterX = travelStartCenterX + (travelEndCenterX - travelStartCenterX) * paperT
          val arcLift = sin(paperT * PI.toFloat())
          val baseCenterY = cableY - with(density) { 4.dp.toPx() } + archPx * 0.45f * arcLift
          val bobOffset = if (isPreparing) breathPhase * bobPx else 0f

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
            else if (isJobError) tiltSign * -6f
            else 0f

          val sheetTranslationX = currentCenterX - sheetWPx / 2f + shakeOffset.value
          val sheetTranslationY = baseCenterY - sheetHPx / 2f + bobOffset

          if (sheetAlpha > 0.01f) {
            Surface(
              modifier =
                Modifier.align(AbsoluteAlignment.TopLeft)
                  .size(width = sheetW, height = sheetH)
                  .testTag("otg_transfer_sheet")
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
                if (isTransferring || isFinalizing) {
                  Box(
                    modifier =
                      Modifier.fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.TopCenter)
                        .graphicsLayer {
                          translationY = (cableScanPhase * with(density) { sheetH.toPx() })
                        }
                        .background(accentColor.copy(alpha = 0.72f))
                  )
                }
              }
            }
          }
        }
      }

      // Integrated real printer telemetry & expandable technical details section
      OtgPrinterInfoSection(
        strings = strings,
        activeDevice = activeDevice,
        onOpenDevices = onOpenDevices,
        onRequestPermission = onRequestPermission,
      )
    }
  }
}
