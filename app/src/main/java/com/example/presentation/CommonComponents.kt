package com.example.presentation

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.AppScreen
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle

data class DockItem(
  val screen: AppScreen,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
  val showLiveDot: Boolean = false,
)

/**
 * Full-bleed atmospheric engineering backdrop combining a faint dot-matrix grid
 * with soft radial phosphor-green ambient light so frosted glass cards have real depth.
 */
@Composable
fun DotMatrixBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val statusColors = LocalStatusColors.current
  val bg = MaterialTheme.colorScheme.background
  val dotColor = statusColors.dotMatrix
  val glowColor = statusColors.phosphorGlow

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(bg)
        .drawWithCache {
          val w = size.width
          val h = size.height
          val maxDim = maxOf(w, h)
          val topCenter = Offset(w * 0.85f, h * 0.08f)
          val topRadius = maxDim * 0.52f
          val topBrush =
            Brush.radialGradient(
              colors = listOf(glowColor, Color.Transparent),
              center = topCenter,
              radius = topRadius,
            )
          val bottomCenter = Offset(w * 0.18f, h * 0.90f)
          val bottomRadius = maxDim * 0.48f
          val bottomBrush =
            Brush.radialGradient(
              colors = listOf(glowColor.copy(alpha = glowColor.alpha * 0.55f), Color.Transparent),
              center = bottomCenter,
              radius = bottomRadius,
            )
          val step = 22.dp.toPx()
          val dotDiameter = 2.1.dp.toPx()
          val dots = ArrayList<Offset>(((w / step).toInt() + 1) * ((h / step).toInt() + 1))
          var y = step * 0.5f
          while (y < h) {
            var x = step * 0.5f
            while (x < w) {
              dots.add(Offset(x, y))
              x += step
            }
            y += step
          }
          onDrawBehind {
            drawCircle(brush = topBrush, radius = topRadius, center = topCenter)
            drawCircle(brush = bottomBrush, radius = bottomRadius, center = bottomCenter)
            if (dots.isNotEmpty()) {
              drawPoints(
                points = dots,
                pointMode = PointMode.Points,
                color = dotColor,
                strokeWidth = dotDiameter,
                cap = StrokeCap.Round,
              )
            }
          }
        },
    content = content,
  )
}

/**
 * Asynchronous local artwork loader backed by Coil 2 with inspection-mode preview fallback.
 */
@Composable
fun HardwareArtwork(
  @DrawableRes drawableRes: Int,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
  alpha: Float = 1f,
) {
  val previewPainter =
    if (LocalInspectionMode.current) painterResource(drawableRes) else null
  AsyncImage(
    model = drawableRes,
    contentDescription = contentDescription,
    placeholder = previewPainter,
    error = previewPainter,
    contentScale = contentScale,
    alpha = alpha,
    modifier = modifier,
  )
}

/**
 * Frosted glass Floating Pill Dock with specular top edge, radiant phosphor active capsule,
 * live real-state dots, spring morphing, and WindowInsets.navigationBars protection.
 */
@Composable
fun FloatingPillDock(
  items: List<DockItem>,
  currentScreen: AppScreen,
  onSelect: (AppScreen) -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val dockShape = RoundedCornerShape(38.dp)

  val bgFade = MaterialTheme.colorScheme.background
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            colors = listOf(Color.Transparent, bgFade.copy(alpha = 0.72f), bgFade.copy(alpha = 0.92f)),
          )
        )
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.widthIn(max = 560.dp)
          .heightIn(min = 68.dp)
          .shadow(
            elevation = if (statusColors.isDark) 24.dp else 16.dp,
            shape = dockShape,
            ambientColor = if (statusColors.isDark) statusColors.ready.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.16f),
            spotColor = if (statusColors.isDark) statusColors.ready.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.22f),
          )
          .clip(dockShape)
          .background(statusColors.dockSurface)
          .border(
            width = 1.dp,
            brush =
              Brush.verticalGradient(
                listOf(
                  statusColors.glassSpecular,
                  statusColors.dockBorder.copy(alpha = 0.45f),
                )
              ),
            shape = dockShape,
          ),
      contentAlignment = Alignment.Center,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        items.forEach { item ->
          val selected = currentScreen == item.screen
          val pillColor by
            animateColorAsState(
              targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
              animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
              label = "dock_pill_bg",
            )
          val iconTint by
            animateColorAsState(
              targetValue =
                if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
              label = "dock_icon_tint",
            )
          val horizontalPad by
            animateDpAsState(
              targetValue = if (selected) 16.dp else 11.dp,
              animationSpec = spring(dampingRatio = 0.74f, stiffness = 400f),
              label = "dock_pill_pad",
            )

          Box(
            modifier =
              Modifier.minimumInteractiveComponentSize()
                .heightIn(min = 56.dp)
                .then(
                  if (selected) {
                    Modifier.shadow(
                      elevation = 10.dp,
                      shape = RoundedCornerShape(30.dp),
                      ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                      spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                    )
                  } else Modifier
                )
                .clip(RoundedCornerShape(30.dp))
                .background(pillColor)
                .clickable(
                  role = Role.Tab,
                  onClick = {
                    if (!selected) {
                      haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSelect(item.screen)
                  },
                )
                .testTag(item.testTag)
                .padding(horizontal = horizontalPad, vertical = 7.dp),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Center,
            ) {
              Box {
                Icon(
                  imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                  contentDescription = item.label,
                  tint = iconTint,
                  modifier = Modifier.size(22.dp),
                )
                if (item.showLiveDot && !selected) {
                  Box(
                    modifier =
                      Modifier.align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-2).dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColors.ready),
                  )
                }
              }
              AnimatedVisibility(
                visible = selected,
                enter = fadeIn(tween(150)) + expandVertically(spring(dampingRatio = 0.76f, stiffness = 420f)),
                exit = fadeOut(tween(110)) + shrinkVertically(tween(130)),
              ) {
                Text(
                  text = item.label,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimary,
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(top = 2.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Compact frosted glass segmented switcher uniting File Picker and Preview inside tab 3.
 */
@Composable
fun FilePreviewSwitcher(
  showPreview: Boolean,
  fileLabel: String,
  previewLabel: String,
  onSelectFile: () -> Unit,
  onSelectPreview: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val shape = RoundedCornerShape(50)

  Box(
    modifier =
      modifier.fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(shape)
          .background(statusColors.glassElevated)
          .border(
            1.dp,
            if (statusColors.isDark) statusColors.glassSpecular else MaterialTheme.colorScheme.outlineVariant,
            shape,
          )
          .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      val items = listOf(
        Triple(false, fileLabel, "file_tab_segment_picker"),
        Triple(true, previewLabel, "file_tab_segment_preview"),
      )
      items.forEach { (isPreviewItem, label, tag) ->
        val selected = showPreview == isPreviewItem
        val bgColor by
          animateColorAsState(
            targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
            label = "segment_bg",
          )
        val fgColor by
          animateColorAsState(
            targetValue =
              if (selected) MaterialTheme.colorScheme.onPrimary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 420f),
            label = "segment_fg",
          )
        Box(
          modifier =
            Modifier.weight(1f)
              .minimumInteractiveComponentSize()
              .clip(shape)
              .background(bgColor)
              .clickable(
                role = Role.Tab,
                onClick = {
                  if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  if (isPreviewItem) onSelectPreview() else onSelectFile()
                },
              )
              .testTag(tag)
              .padding(vertical = 10.dp, horizontal = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
fun SectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  trailing: @Composable (() -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(top = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onBackground,
    )
    trailing?.invoke()
  }
}

/**
 * Breathing phosphor status dot — strictly used for real connected & ready hardware or active jobs.
 */
@Composable
fun PulsingStatusDot(
  color: Color,
  pulse: Boolean,
  modifier: Modifier = Modifier,
) {
  if (!pulse) {
    Box(modifier = modifier.size(8.dp).clip(CircleShape).background(color))
    return
  }
  val transition = rememberInfiniteTransition(label = "phosphor_pulse")
  val scale by
    transition.animateFloat(
      initialValue = 0.9f,
      targetValue = 2.0f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1350, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "pulse_scale",
    )
  val alpha by
    transition.animateFloat(
      initialValue = 0.72f,
      targetValue = 0f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1350, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "pulse_alpha",
    )
  Box(modifier = modifier.size(14.dp), contentAlignment = Alignment.Center) {
    Box(
      modifier =
        Modifier.size(8.dp)
          .scale(scale)
          .alpha(alpha)
          .clip(CircleShape)
          .background(color),
    )
    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
  }
}

@Composable
fun StatusPill(
  text: String,
  contentColor: Color,
  containerColor: Color,
  modifier: Modifier = Modifier,
  showDot: Boolean = true,
  pulseDot: Boolean = false,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = containerColor.copy(alpha = 0.88f),
    border = BorderStroke(0.75.dp, contentColor.copy(alpha = 0.36f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (showDot) {
        PulsingStatusDot(color = contentColor, pulse = pulseDot)
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Translucent glassmorphic Bento surface with directional top specular rim lighting.
 */
@Composable
fun OutlinedSurfaceCard(
  modifier: Modifier = Modifier,
  borderColor: Color? = null,
  containerColor: Color? = null,
  content: @Composable () -> Unit,
) {
  val statusColors = LocalStatusColors.current
  val shape = MaterialTheme.shapes.large
  val topEdge =
    borderColor?.copy(alpha = 0.7f)
      ?: if (statusColors.isDark) statusColors.glassSpecular else Color.White
  val bottomEdge =
    borderColor?.copy(alpha = 0.25f)
      ?: MaterialTheme.colorScheme.outlineVariant

  Box(
    modifier =
      modifier.fillMaxWidth()
        .clip(shape)
        .background(containerColor ?: statusColors.glassSurface)
        .border(
          width = 1.dp,
          brush = Brush.verticalGradient(listOf(topEdge, bottomEdge)),
          shape = shape,
        ),
  ) {
    content()
  }
}

@Composable
fun BentoMetricTile(
  icon: ImageVector,
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  accentContainer: Color = MaterialTheme.colorScheme.primaryContainer,
  subtitle: String? = null,
  isMonoValue: Boolean = false,
  onClick: (() -> Unit)? = null,
) {
  val statusColors = LocalStatusColors.current
  val haptics = LocalHapticFeedback.current
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scale by
    animateFloatAsState(
      targetValue = if (pressed && onClick != null) 0.968f else 1f,
      animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
      label = "bento_press_scale",
    )
  val shape = MaterialTheme.shapes.large

  val clickModifier =
    if (onClick != null) {
      Modifier.clickable(
        interactionSource = interactionSource,
        indication = ripple(),
        onClick = {
          haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onClick()
        },
      )
    } else Modifier

  Box(
    modifier =
      modifier.scale(scale)
        .clip(shape)
        .background(statusColors.glassSurface)
        .border(
          width = 1.dp,
          brush =
            Brush.verticalGradient(
              listOf(
                if (statusColors.isDark) statusColors.glassSpecular else Color.White,
                MaterialTheme.colorScheme.outlineVariant,
              )
            ),
          shape = shape,
        )
        .then(clickModifier),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier.size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accentContainer.copy(alpha = 0.9f))
            .border(0.75.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(19.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = value,
        style =
          if (isMonoValue) MonoDataStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize)
          else MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/**
 * Proportional visual miniature of the selected standard paper size.
 */
@Composable
fun PaperRatioPreview(
  widthMm: Double,
  heightMm: Double,
  modifier: Modifier = Modifier,
) {
  val statusColors = LocalStatusColors.current
  val ratio = (widthMm / heightMm.coerceAtLeast(1.0)).toFloat().coerceIn(0.28f, 1.8f)
  val boxW = if (ratio >= 1f) 34.dp else (34.dp * ratio).coerceAtLeast(14.dp)
  val boxH = if (ratio <= 1f) 34.dp else (34.dp / ratio).coerceAtLeast(14.dp)

  Box(
    modifier = modifier.size(42.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(width = boxW, height = boxH)
          .clip(RoundedCornerShape(4.dp))
          .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
          .border(1.dp, statusColors.ready.copy(alpha = 0.7f), RoundedCornerShape(4.dp)),
    )
  }
}

@Composable
fun KeyValueRow(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  isMono: Boolean = false,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = value,
      style = if (isMono) MonoDataStyle else MaterialTheme.typography.bodyMedium,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun InfoBanner(
  text: String,
  icon: ImageVector = Icons.Outlined.Info,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = containerColor.copy(alpha = 0.85f),
    border = BorderStroke(0.75.dp, contentColor.copy(alpha = 0.28f)),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(19.dp),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = contentColor,
      )
    }
  }
}

@Composable
fun EmptyStateBlock(
  icon: ImageVector,
  title: String,
  hint: String,
  modifier: Modifier = Modifier,
  @DrawableRes artworkRes: Int? = null,
  action: @Composable (() -> Unit)? = null,
) {
  val statusColors = LocalStatusColors.current
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (artworkRes != null) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(152.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(
              1.dp,
              Brush.verticalGradient(
                listOf(statusColors.glassSpecular, statusColors.dockBorder.copy(alpha = 0.28f))
              ),
              RoundedCornerShape(20.dp),
            ),
      ) {
        HardwareArtwork(
          drawableRes = artworkRes,
          contentDescription = title,
          modifier = Modifier.fillMaxSize(),
        )
      }
    } else {
      Box(
        modifier =
          Modifier.size(64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(28.dp),
        )
      }
    }
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    Text(
      text = hint,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (action != null) {
      Spacer(modifier = Modifier.height(4.dp))
      action()
    }
  }
}
