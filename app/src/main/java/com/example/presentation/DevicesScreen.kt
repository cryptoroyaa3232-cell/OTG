package com.example.presentation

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.UsbOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.AppStrings
import com.example.core.ByteFormatters
import com.example.domain.CompatibilityEvaluator
import com.example.domain.CompatibilityStatus
import com.example.domain.KnownPrinterProfile
import com.example.domain.PaperSize
import com.example.domain.UsbDeviceInfo
import com.example.drivers.DriverRegistry
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DevicesScreen(
  strings: AppStrings,
  language: AppLanguage,
  isUsbHostSupported: Boolean,
  attachedDevices: List<UsbDeviceInfo>,
  selectedDeviceName: String?,
  knownPrinters: List<KnownPrinterProfile>,
  usbNotice: String?,
  onRefresh: () -> Unit,
  onSelectDevice: (String) -> Unit,
  onRequestPermission: (String) -> Unit,
  onDeleteProfile: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val isPersian = language == AppLanguage.PERSIAN

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = strings.devicesTitle,
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        FilledTonalButton(
          onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onRefresh()
          },
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.height(48.dp).testTag("devices_refresh_button"),
        ) {
          Icon(
            Icons.Outlined.Refresh,
            contentDescription = stringResource(R.string.cd_refresh_usb),
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(strings.refresh)
        }
      }
    }

    if (!isUsbHostSupported) {
      item {
        InfoBanner(
          text = strings.usbHostUnsupported,
          icon = Icons.Outlined.WarningAmber,
          containerColor = statusColors.errorContainer,
          contentColor = statusColors.error,
        )
      }
    }

    if (!usbNotice.isNullOrBlank()) {
      item {
        InfoBanner(
          text = usbNotice,
          icon = Icons.Outlined.WarningAmber,
          containerColor = statusColors.warningContainer,
          contentColor = statusColors.warning,
        )
      }
    }

    item { SectionHeader(title = "${strings.attachedDevicesSection} (${attachedDevices.size})") }

    if (attachedDevices.isEmpty()) {
      item {
        OutlinedSurfaceCard {
          EmptyStateBlock(
            icon = Icons.Outlined.UsbOff,
            title = strings.noUsbDevicesFound,
            hint = strings.noUsbDevicesHint,
            artworkRes = R.drawable.img_empty_usb_cable_1798531886010,
            action = {
              OutlinedButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onRefresh()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp).testTag("devices_empty_refresh_button"),
              ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.refresh)
              }
            },
          )
        }
      }
    } else {
      items(attachedDevices, key = { it.systemDeviceName }) { device ->
        AttachedDeviceCard(
          device = device,
          isSelected = device.systemDeviceName == selectedDeviceName,
          strings = strings,
          onSelect = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectDevice(device.systemDeviceName)
          },
          onRequestPermission = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onRequestPermission(device.systemDeviceName)
          },
        )
      }
    }

    // Known Printer Profiles saved in Room
    item { SectionHeader(title = strings.savedPrintersSection) }

    if (knownPrinters.isEmpty()) {
      item {
        OutlinedSurfaceCard {
          Text(
            text = strings.noSavedPrinters,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
          )
        }
      }
    } else {
      items(knownPrinters, key = { it.vidPid }) { profile ->
        val paper = PaperSize.fromId(profile.preferredPaperId)
        val dateStr =
          remember(profile.lastSeenMillis) {
            SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(profile.lastSeenMillis))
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
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = profile.displayName,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = profile.vidPid,
                  style = MonoDataStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              StatusPill(
                text = if (profile.isCompatible) profile.detectedDriver else strings.incompatibleDriverTitle,
                contentColor = if (profile.isCompatible) statusColors.ready else statusColors.error,
                containerColor = if (profile.isCompatible) statusColors.readyContainer else statusColors.errorContainer,
              )
              IconButton(
                onClick = {
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onDeleteProfile(profile.vidPid)
                },
              ) {
                Icon(
                  Icons.Outlined.DeleteOutline,
                  contentDescription = stringResource(R.string.cd_delete_item),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            KeyValueRow(
              label = strings.preferredPaper,
              value = if (isPersian) paper.displayNameFa else paper.displayNameEn,
            )
            KeyValueRow(label = strings.lastSeen, value = dateStr, isMono = true)
          }
        }
      }
    }

    // Driver Architecture Registry — strictly honest about implemented vs not implemented protocols
    item { SectionHeader(title = strings.driverRegistryTitle) }

    item {
      OutlinedSurfaceCard {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          InfoBanner(
            text = strings.driverExtensibleNote,
            icon = Icons.Outlined.Memory,
            containerColor = statusColors.infoContainer,
            contentColor = statusColors.info,
          )
          DriverRegistry.allDescriptors.forEachIndexed { idx, desc ->
            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (isPersian) desc.nameFa else desc.nameEn,
                  style = MaterialTheme.typography.titleSmall,
                )
                Text(
                  text = if (isPersian) desc.summaryFa else desc.summaryEn,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.width(8.dp))
              StatusPill(
                text = if (desc.isImplemented) strings.driverReadyLabel else strings.driverNotImplementedLabel,
                contentColor = if (desc.isImplemented) statusColors.ready else MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = if (desc.isImplemented) statusColors.readyContainer else MaterialTheme.colorScheme.surfaceVariant,
                showDot = desc.isImplemented,
              )
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(8.dp)) }
  }
}

@Composable
private fun SpecCell(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = statusColors.glassElevated.copy(alpha = 0.78f),
    border =
      androidx.compose.foundation.BorderStroke(
        0.75.dp,
        if (statusColors.isDark) statusColors.glassSpecular else MaterialTheme.colorScheme.outlineVariant,
      ),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style = MonoDataStyle,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun AttachedDeviceCard(
  device: UsbDeviceInfo,
  isSelected: Boolean,
  strings: AppStrings,
  onSelect: () -> Unit,
  onRequestPermission: () -> Unit,
) {
  val statusColors = LocalStatusColors.current
  val primaryIface = device.interfaces.firstOrNull()
  val isReady = device.isCompatible && device.hasPermission
  val borderColor =
    when {
      isReady -> statusColors.ready.copy(alpha = 0.55f)
      !device.isCompatible -> statusColors.error.copy(alpha = 0.5f)
      else -> statusColors.warning.copy(alpha = 0.5f)
    }

  OutlinedSurfaceCard(borderColor = borderColor) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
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
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                  when {
                    isReady -> statusColors.readyContainer
                    !device.isCompatible -> statusColors.errorContainer
                    else -> statusColors.warningContainer
                  }
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Outlined.Usb,
              contentDescription = null,
              tint =
                when {
                  isReady -> statusColors.ready
                  !device.isCompatible -> statusColors.error
                  else -> statusColors.warning
                },
              modifier = Modifier.size(20.dp),
            )
          }
          Column {
            Text(
              text = device.displayName,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = device.manufacturerName ?: strings.notAvailable,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (isSelected) {
          StatusPill(
            text = strings.selectedBadge,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            showDot = isReady,
            pulseDot = isReady,
          )
        }
      }

      // 2x2 Hardware Spec Bento Mini-Grid
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          SpecCell(
            label = strings.vendorId,
            value = "${ByteFormatters.formatHex16(device.vendorId)} (${device.vendorId})",
            modifier = Modifier.weight(1f),
          )
          SpecCell(
            label = strings.productId,
            value = "${ByteFormatters.formatHex16(device.productId)} (${device.productId})",
            modifier = Modifier.weight(1f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          SpecCell(
            label = strings.usbClass,
            value =
              CompatibilityEvaluator.usbClassLabel(
                device.matchedInterfaceClass ?: primaryIface?.interfaceClass ?: device.deviceClass
              ),
            modifier = Modifier.weight(1f),
          )
          SpecCell(
            label = strings.bulkOutEndpoint,
            value = device.bulkOutEndpointAddress?.let { ByteFormatters.formatHex8(it) } ?: strings.endpointMissing,
            modifier = Modifier.weight(1f),
          )
        }
      }

      KeyValueRow(
        label = strings.interfacesCount,
        value =
          if (device.matchedInterfaceId != null) {
            "${device.interfaces.size} (#${device.matchedInterfaceId}, alt ${device.matchedAlternateSetting ?: 0})"
          } else {
            device.interfaces.size.toString()
          },
        isMono = true,
      )
      KeyValueRow(
        label = strings.permissionStatus,
        value = if (device.hasPermission) strings.granted else strings.notGranted,
        valueColor = if (device.hasPermission) statusColors.ready else statusColors.warning,
      )

      when (device.compatibility) {
        CompatibilityStatus.COMPATIBLE_ESC_POS -> {
          InfoBanner(
            text = strings.compatibleEscPos,
            icon = Icons.Outlined.CheckCircle,
            containerColor = statusColors.readyContainer,
            contentColor = statusColors.ready,
          )
        }
        CompatibilityStatus.COMPATIBLE_USB_PRINTER_CLASS -> {
          InfoBanner(
            text = strings.compatibleUsbPrinterClass,
            icon = Icons.Outlined.CheckCircle,
            containerColor = statusColors.readyContainer,
            contentColor = statusColors.ready,
          )
        }
        CompatibilityStatus.INCOMPATIBLE_NO_DRIVER -> {
          InfoBanner(
            text = "${strings.incompatibleDriverTitle}: ${strings.incompatibleDriverMessage}",
            icon = Icons.Outlined.WarningAmber,
            containerColor = statusColors.errorContainer,
            contentColor = statusColors.error,
          )
        }
      }

      if (!device.hasPermission) {
        InfoBanner(
          text = strings.needsPermissionBanner,
          containerColor = statusColors.warningContainer,
          contentColor = statusColors.warning,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (!device.hasPermission) {
          Button(
            onClick = onRequestPermission,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("request_usb_permission_button"),
          ) {
            Text(strings.requestUsbPermission, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
        FilledTonalButton(
          onClick = onSelect,
          enabled = !isSelected,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("select_printer_button"),
        ) {
          Text(
            if (isSelected) strings.selectedBadge else strings.selectThisPrinter,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}
