package com.example.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.SettingsInputComponent
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.AppStrings
import com.example.domain.CompatibilityEvaluator
import com.example.domain.UsbDeviceInfo
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import java.util.Locale

/**
 * Compact, expandable real hardware summary footer embedded inside the OTG status hero card.
 * Displays strictly verified UsbManager metadata with LTR-locked hex identifiers and live actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OtgPrinterInfoSection(
  strings: AppStrings,
  activeDevice: UsbDeviceInfo?,
  onOpenDevices: (() -> Unit)?,
  onRequestPermission: ((UsbDeviceInfo) -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  var detailsExpanded by rememberSaveable { mutableStateOf(false) }
  val chevronAngle by
    animateFloatAsState(
      targetValue = if (detailsExpanded) 180f else 0f,
      animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
      label = "otg_details_chevron",
    )

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

    if (activeDevice == null) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = strings.noPrinterConnected,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = strings.otgNoPrinterSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onOpenDevices != null) {
          OutlinedButton(
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onOpenDevices()
            },
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("otg_open_devices_button"),
          ) {
            Icon(Icons.Outlined.Usb, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(strings.connectPrinterAction)
          }
        }
      }
      return@Column
    }

    // Real attached printer headline + LTR VID:PID pill
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = activeDevice.displayName.ifBlank { activeDevice.productName ?: strings.transferDefaultPrinter },
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        activeDevice.manufacturerName?.takeIf { it.isNotBlank() }?.let { mfg ->
          Text(
            text = mfg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(Modifier.width(10.dp))
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
          border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Text(
            text = activeDevice.vidPidKey,
            style = MonoDataStyle.copy(textDirection = TextDirection.Ltr),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
          )
        }
      }
    }

    // Compact summary badges: USB Permission, Driver Compatibility, Bulk OUT
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OtgMiniStatusChip(
        icon = if (activeDevice.hasPermission) Icons.Outlined.CheckCircle else Icons.Outlined.LockOpen,
        text = if (activeDevice.hasPermission) strings.granted else strings.notGranted,
        fg = if (activeDevice.hasPermission) statusColors.ready else statusColors.warning,
        bg = if (activeDevice.hasPermission) statusColors.readyContainer else statusColors.warningContainer,
      )
      OtgMiniStatusChip(
        icon = if (activeDevice.isCompatible) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
        text = if (activeDevice.isCompatible) strings.otgCompatibleShort else strings.otgCableIncompatible,
        fg = if (activeDevice.isCompatible) statusColors.ready else statusColors.error,
        bg = if (activeDevice.isCompatible) statusColors.readyContainer else statusColors.errorContainer,
      )
      val bulkOutHex = activeDevice.bulkOutEndpointAddress?.let { String.format(Locale.US, "0x%02X", it and 0xFF) }
      OtgMiniStatusChip(
        icon = Icons.Outlined.SettingsInputComponent,
        text = if (bulkOutHex != null) "Bulk OUT $bulkOutHex" else strings.otgBulkOutMissing,
        fg = if (bulkOutHex != null) statusColors.info else statusColors.error,
        bg = if (bulkOutHex != null) statusColors.infoContainer else statusColors.errorContainer,
        forceLtr = bulkOutHex != null,
      )
    }

    // Contextual action: request real USB permission if missing
    if (!activeDevice.hasPermission && onRequestPermission != null) {
      Button(
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onRequestPermission(activeDevice)
        },
        shape = RoundedCornerShape(14.dp),
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("otg_request_permission_button"),
      ) {
        Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(strings.requestUsbPermission)
      }
    }

    // Expandable technical details toggle (48.dp minimum touch target)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
          .clickable(
            role = Role.Button,
            onClick = {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              detailsExpanded = !detailsExpanded
            },
          )
          .testTag("otg_details_toggle")
          .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (detailsExpanded) strings.otgTechDetailsCollapse else strings.otgTechDetailsExpand,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Icon(
        imageVector = Icons.Outlined.ExpandMore,
        contentDescription = if (detailsExpanded) strings.otgTechDetailsCollapse else strings.otgTechDetailsExpand,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp).rotate(chevronAngle),
      )
    }

    AnimatedVisibility(
      visible = detailsExpanded,
      enter = fadeIn() + expandVertically(spring(dampingRatio = 0.84f, stiffness = 360f)),
      exit = fadeOut() + shrinkVertically(spring(dampingRatio = 0.86f, stiffness = 380f)),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("otg_technical_details"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        val bulkOutText =
          activeDevice.bulkOutEndpointAddress?.let { String.format(Locale.US, "0x%02X", it and 0xFF) }
            ?: strings.endpointMissing
        val bulkInText =
          activeDevice.bulkInEndpointAddress?.let { String.format(Locale.US, "0x%02X", it and 0xFF) }
            ?: strings.endpointMissing
        val classLabel =
          CompatibilityEvaluator.usbClassLabel(
            activeDevice.matchedInterfaceClass ?: activeDevice.deviceClass
          )
        OtgTechDetailRow(strings.otgDeviceClassLabel, classLabel)
        OtgTechDetailRow(
          strings.otgMatchedInterfaceLabel,
          activeDevice.matchedInterfaceId?.let { "#$it (${activeDevice.interfaces.size} total)" }
            ?: strings.notAvailable,
        )
        OtgTechDetailRow(strings.bulkOutEndpoint, bulkOutText)
        OtgTechDetailRow(strings.bulkInEndpoint, bulkInText)
        OtgTechDetailRow(
          strings.otgRecommendedDriverLabel,
          activeDevice.recommendedDriver?.label ?: strings.otgCableIncompatible,
        )
        if (!activeDevice.isCompatible) {
          Spacer(Modifier.size(4.dp))
          InfoBanner(
            text = strings.incompatibleDriverMessage,
            icon = Icons.Outlined.WarningAmber,
            containerColor = statusColors.errorContainer,
            contentColor = statusColors.error,
          )
        }
      }
    }
  }
}

@Composable
private fun OtgMiniStatusChip(
  icon: ImageVector,
  text: String,
  fg: Color,
  bg: Color,
  forceLtr: Boolean = false,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = bg.copy(alpha = 0.85f),
    border = BorderStroke(0.75.dp, fg.copy(alpha = 0.3f)),
  ) {
    val content: @Composable () -> Unit = {
      Row(
        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
        Text(
          text = text,
          style =
            if (forceLtr) MonoDataStyle.copy(textDirection = TextDirection.Ltr)
            else MaterialTheme.typography.labelSmall,
          color = fg,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    if (forceLtr) {
      CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { content() }
    } else {
      content()
    }
  }
}

@Composable
private fun OtgTechDetailRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(10.dp))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
      Text(
        text = value,
        style = MonoDataStyle.copy(textDirection = TextDirection.Ltr),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
