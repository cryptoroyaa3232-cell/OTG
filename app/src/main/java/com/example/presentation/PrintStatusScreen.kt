package com.example.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.AppStrings
import com.example.core.ByteFormatters
import com.example.domain.PrintJobProgress
import com.example.domain.PrintStage
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle

@Composable
fun PrintStatusScreen(
  strings: AppStrings,
  language: AppLanguage,
  progress: PrintJobProgress,
  canRetry: Boolean,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
  previewBitmap: Bitmap? = null,
  printerLabel: String? = null,
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val isPersian = language == AppLanguage.PERSIAN

  val (stageText, icon, fg, bg) =
    when (progress.stage) {
      PrintStage.IDLE -> Quad(strings.statusIdleTitle, Icons.Outlined.Print, statusColors.info, statusColors.infoContainer)
      PrintStage.VALIDATING -> Quad(strings.stageValidating, Icons.Outlined.Print, statusColors.info, statusColors.infoContainer)
      PrintStage.OPENING_USB -> Quad(strings.stageOpeningUsb, Icons.Outlined.Print, statusColors.info, statusColors.infoContainer)
      PrintStage.RENDERING -> Quad(strings.stageRendering, Icons.Outlined.Print, statusColors.info, statusColors.infoContainer)
      PrintStage.ENCODING -> Quad(strings.stageEncoding, Icons.Outlined.Print, statusColors.info, statusColors.infoContainer)
      PrintStage.TRANSFERRING -> Quad(strings.stageTransferring, Icons.Outlined.Print, statusColors.ready, statusColors.readyContainer)
      PrintStage.FINALIZING -> Quad(strings.stageFinalizing, Icons.Outlined.Print, statusColors.ready, statusColors.readyContainer)
      PrintStage.COMPLETED -> Quad(strings.stageCompleted, Icons.Outlined.CheckCircle, statusColors.ready, statusColors.readyContainer)
      PrintStage.FAILED -> Quad(strings.stageFailed, Icons.Outlined.ErrorOutline, statusColors.error, statusColors.errorContainer)
      PrintStage.CANCELLED -> Quad(strings.stageCancelled, Icons.Outlined.Cancel, statusColors.warning, statusColors.warningContainer)
      PrintStage.INCOMPATIBLE -> Quad(strings.stageIncompatible, Icons.Outlined.WarningAmber, statusColors.error, statusColors.errorContainer)
    }

  val terminalBg = Color(0xFF0B0E0D)
  val terminalBorder = Color(0xFF1F2723)
  val terminalText = Color(0xFFCDE0D4)
  val terminalPrompt = Color(0xFF22C55E)

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
        text = strings.statusTitle,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }

    // Live USB OTG Paper Transfer Visualizer (only visible once printing starts)
    item {
      AnimatedVisibility(
        visible = progress.stage != PrintStage.IDLE,
        enter = fadeIn() + expandVertically(spring(dampingRatio = 0.85f, stiffness = 360f)),
        exit = fadeOut() + shrinkVertically(spring(dampingRatio = 0.85f, stiffness = 360f)),
      ) {
        OtgPaperTransferVisualizer(
          strings = strings,
          progress = progress,
          previewBitmap = previewBitmap,
          printerLabel = printerLabel?.takeIf { it.isNotBlank() } ?: strings.transferDefaultPrinter,
        )
      }
    }

    // Hero Progress Bento Tile
    item {
      OutlinedSurfaceCard(
        borderColor =
          if (progress.stage == PrintStage.IDLE) MaterialTheme.colorScheme.outlineVariant
          else fg.copy(alpha = 0.45f),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(44.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(bg),
              contentAlignment = Alignment.Center,
            ) {
              Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = stageText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              if (progress.isRunning) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  PulsingStatusDot(color = fg, pulse = true)
                  Text(
                    text = "${(progress.progressFraction * 100).toInt()}%",
                    style = MonoDataStyle,
                    color = fg,
                  )
                }
              }
            }
          }

          if (progress.stage == PrintStage.IDLE) {
            Text(
              text = strings.statusIdleHint,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            // Large monospace bytes telemetry readout
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = strings.bytesTransferredLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text =
                    "${ByteFormatters.formatBytes(progress.bytesSent, isPersian)} / ${ByteFormatters.formatBytes(progress.totalBytes, isPersian)}",
                  style = MonoDataStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }

            if (progress.isRunning && progress.totalBytes == 0L) {
              LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
              )
            } else {
              LinearProgressIndicator(
                progress = { progress.progressFraction },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = fg,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
              )
            }

            if (progress.totalPages > 0 && progress.totalCopies > 0) {
              KeyValueRow(
                label = strings.pages,
                value =
                  strings.currentPageCopyLabel(
                    progress.currentPage,
                    progress.totalPages,
                    progress.currentCopy,
                    progress.totalCopies,
                  ),
              )
            }
          }

          if (!progress.errorMessage.isNullOrBlank()) {
            InfoBanner(
              text = "${strings.errorDetailsTitle}: ${progress.errorMessage}",
              icon = Icons.Outlined.ErrorOutline,
              containerColor = bg,
              contentColor = fg,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (progress.isRunning) {
              OutlinedButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onCancel()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("cancel_print_button"),
              ) {
                Text(strings.cancelPrintButton)
              }
            } else if (canRetry && progress.stage != PrintStage.IDLE) {
              Button(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                  onRetry()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("retry_print_button"),
              ) {
                Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.printAgainButton)
              }
            }
          }
        }
      }
    }

    item {
      InfoBanner(
        text = strings.physicalTestDisclaimer,
        containerColor = statusColors.infoContainer,
        contentColor = statusColors.info,
      )
    }

    // Frosted Smoked-Glass Terminal Live Job Log Container
    if (progress.logLines.isNotEmpty()) {
      item { SectionHeader(title = strings.jobLogTitle) }
      item {
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(22.dp),
          color = terminalBg.copy(alpha = 0.9f),
          border =
            BorderStroke(
              1.dp,
              androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(terminalPrompt.copy(alpha = 0.45f), terminalBorder)
              ),
            ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Terminal,
                contentDescription = null,
                tint = terminalPrompt,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "OTG-USB LOG",
                style = MonoDataStyle,
                color = terminalPrompt,
              )
            }
            HorizontalDivider(color = terminalBorder)
            progress.logLines.forEachIndexed { idx, line ->
              if (idx > 0) HorizontalDivider(color = terminalBorder.copy(alpha = 0.5f))
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Text(
                  text = "›",
                  style = MonoDataStyle,
                  color = terminalPrompt,
                )
                Text(
                  text = line,
                  style = MonoDataStyle,
                  color = terminalText,
                )
              }
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(8.dp)) }
  }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
