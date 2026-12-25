package com.j1it.app.ui.wheel

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class PixelThemeColors(
  val background: Color,
  val surface: Color,
  val cardBg: Color,
  val ink: Color,
  val border: Color,
  val muted: Color,
  val gold: Color = Color(0xFFFFCA3A),
  val coral: Color = Color(0xFFFF595E),
  val teal: Color = Color(0xFF2A9D8F),
  val blue: Color = Color(0xFF1982C4),
  val purple: Color = Color(0xFF6A4C93),
  val orange: Color = Color(0xFFF77F00),
)

val LightPixelColors = PixelThemeColors(
  background = Color(0xFFFFF6E5),
  surface = Color(0xFFFFFFFF),
  cardBg = Color(0xFFFFEFC8),
  ink = Color(0xFF232230),
  border = Color(0xFF232230),
  muted = Color(0xFF6D6875),
)

val DarkPixelColors = PixelThemeColors(
  background = Color(0xFF181825),
  surface = Color(0xFF26263A),
  cardBg = Color(0xFF2E2E44),
  ink = Color(0xFFFFF6E5),
  border = Color(0xFF11111B),
  muted = Color(0xFFA6ADC8),
)

val LocalPixelColors = compositionLocalOf { LightPixelColors }

object PixelPalette {
  val Gold = Color(0xFFFFCA3A)
  val Coral = Color(0xFFFF595E)
  val Teal = Color(0xFF2A9D8F)
  val Blue = Color(0xFF1982C4)
  val Purple = Color(0xFF6A4C93)
  val Orange = Color(0xFFF77F00)
}

// Rounded Pixel shapes: crisp retro pixel borders & drop shadows with smooth rounded corners.
val PixelCardShape = RoundedCornerShape(14.dp)
val PixelButtonShape = RoundedCornerShape(10.dp)
val PixelChipShape = RoundedCornerShape(10.dp)

@Composable
fun PixelPanel(
  modifier: Modifier = Modifier,
  backgroundColor: Color = LocalPixelColors.current.surface,
  borderColor: Color = LocalPixelColors.current.border,
  shadowOffset: Dp = 3.dp,
  cornerRadius: Dp = 14.dp,
  contentPadding: PaddingValues = PaddingValues(12.dp),
  content: @Composable BoxScope.() -> Unit,
) {
  val shape = RoundedCornerShape(cornerRadius)
  Box(
    modifier = modifier
      .drawBehind {
        val offsetPx = shadowOffset.toPx()
        val rPx = cornerRadius.toPx()
        drawRoundRect(
          color = borderColor,
          topLeft = Offset(offsetPx, offsetPx),
          size = size,
          cornerRadius = CornerRadius(rPx, rPx),
        )
      }
      .clip(shape)
      .background(backgroundColor, shape)
      .border(2.dp, borderColor, shape)
      .padding(contentPadding),
    content = content,
  )
}

@Composable
fun PixelButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = PixelPalette.Gold,
  contentColor: Color = Color(0xFF232230),
  fontSize: TextUnit = 12.sp,
  contentPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
) {
  val colors = LocalPixelColors.current
  val haptic = LocalHapticFeedback.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressShift by animateFloatAsState(
    targetValue = if (isPressed && enabled) 1.5f else 0f,
    animationSpec = tween(durationMillis = 70),
    label = "pixelBtnPress",
  )

  val bg = if (enabled) containerColor else colors.muted.copy(alpha = 0.35f)
  val fg = if (enabled) contentColor else colors.muted

  Box(
    modifier = modifier
      .drawBehind {
        val offsetPx = 2.5.dp.toPx()
        val rPx = 10.dp.toPx()
        drawRoundRect(
          color = colors.border,
          topLeft = Offset(offsetPx, offsetPx),
          size = size,
          cornerRadius = CornerRadius(rPx, rPx),
        )
      }
      .graphicsLayer {
        translationX = pressShift.dp.toPx()
        translationY = pressShift.dp.toPx()
      }
      .clip(PixelButtonShape)
      .background(bg, PixelButtonShape)
      .border(2.dp, colors.border, PixelButtonShape)
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        enabled = enabled,
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onClick()
        },
      )
      .padding(contentPadding),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      color = fg,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
      fontSize = fontSize,
      maxLines = 1,
      softWrap = false,
    )
  }
}

@Composable
fun PixelChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selectedColor: Color = PixelPalette.Gold,
  fontSize: TextUnit = 11.sp,
  contentPadding: PaddingValues = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
) {
  val colors = LocalPixelColors.current
  val haptic = LocalHapticFeedback.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.94f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "chipScale",
  )
  val textColor = if (selected && selectedColor == PixelPalette.Gold) {
    Color(0xFF232230)
  } else {
    colors.ink
  }

  Surface(
    onClick = {
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      onClick()
    },
    interactionSource = interactionSource,
    modifier = modifier.graphicsLayer {
      scaleX = scale
      scaleY = scale
    },
    shape = PixelChipShape,
    color = if (selected) selectedColor else colors.surface,
    border = BorderStroke(1.5.dp, colors.border),
  ) {
    Box(
      modifier = Modifier.padding(contentPadding),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        color = textColor,
        fontFamily = FontFamily.Monospace,
        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
        fontSize = fontSize,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

@Composable
fun PixelProgressBar(
  progress: Float,
  modifier: Modifier = Modifier,
  fillColor: Color = PixelPalette.Teal,
  height: Dp = 12.dp,
) {
  val colors = LocalPixelColors.current
  val animatedFraction by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
    label = "pixelXpBar",
  )

  val barShape = RoundedCornerShape(8.dp)
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .clip(barShape)
      .background(colors.background, barShape)
      .border(1.5.dp, colors.border, barShape)
      .padding(2.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth(animatedFraction)
        .fillMaxHeight()
        .clip(RoundedCornerShape(6.dp))
        .background(fillColor),
    )
  }
}

@Composable
fun PixelDialogWindow(
  title: String,
  onDismiss: () -> Unit,
  headerColor: Color = LocalPixelColors.current.gold,
  headerTextColor: Color = Color(0xFF232230),
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = LocalPixelColors.current
  val anim = remember { Animatable(0.84f) }
  LaunchedEffect(Unit) {
    anim.animateTo(
      targetValue = 1f,
      animationSpec = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow,
      ),
    )
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    val dialogShape = RoundedCornerShape(16.dp)
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .graphicsLayer {
          scaleX = anim.value
          scaleY = anim.value
          alpha = ((anim.value - 0.84f) / 0.16f).coerceIn(0.2f, 1f)
        }
        .drawBehind {
          val offsetPx = 4.dp.toPx()
          val rPx = 16.dp.toPx()
          drawRoundRect(
            color = colors.border,
            topLeft = Offset(offsetPx, offsetPx),
            size = size,
            cornerRadius = CornerRadius(rPx, rPx),
          )
        }
        .clip(dialogShape)
        .background(colors.cardBg, dialogShape)
        .border(2.dp, colors.border, dialogShape),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(headerColor)
            .border(1.5.dp, colors.border)
            .padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            color = headerTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Box(
            modifier = Modifier
              .size(24.dp)
              .clip(RoundedCornerShape(7.dp))
              .background(colors.surface, RoundedCornerShape(7.dp))
              .border(1.5.dp, colors.border, RoundedCornerShape(7.dp))
              .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "✕",
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 11.sp,
              color = colors.ink,
            )
          }
        }
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          content = content,
        )
      }
    }
  }
}

@Composable
fun PixelSprite(
  @DrawableRes resId: Int,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Fit,
) {
  val bitmap = ImageBitmap.imageResource(id = resId)
  Image(
    bitmap = bitmap,
    contentDescription = contentDescription,
    modifier = modifier.clip(RoundedCornerShape(8.dp)),
    contentScale = contentScale,
    filterQuality = FilterQuality.None,
  )
}

enum class NavIconType {
  COMBO,
  LIST,
  WHEEL,
  TROPHY,
  CLOUD,
}

@Composable
fun NavVectorIcon(
  type: NavIconType,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier.size(20.dp)) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (type) {
      NavIconType.WHEEL -> {
        val c = Offset(w / 2f, h / 2f)
        val r = w * 0.40f
        drawCircle(color = tint, radius = r, center = c, style = stroke)
        drawCircle(color = tint, radius = r * 0.25f, center = c)
        for (i in 0 until 6) {
          val a = Math.toRadians(i * 60.0)
          drawLine(
            color = tint,
            start = c,
            end = Offset(c.x + (r * kotlin.math.cos(a)).toFloat(), c.y + (r * kotlin.math.sin(a)).toFloat()),
            strokeWidth = w * 0.08f,
            cap = StrokeCap.Round,
          )
        }
      }
      NavIconType.COMBO -> {
        drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.22f, h * 0.25f))
        drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.78f, h * 0.50f))
        drawCircle(color = tint, radius = w * 0.11f, center = Offset(w * 0.25f, h * 0.78f))
        val path = Path().apply {
          moveTo(w * 0.30f, h * 0.28f)
          lineTo(w * 0.70f, h * 0.48f)
          lineTo(w * 0.33f, h * 0.74f)
        }
        drawPath(path, color = tint, style = stroke)
      }
      NavIconType.LIST -> {
        for (row in 0 until 3) {
          val y = h * (0.26f + row * 0.24f)
          drawCircle(color = tint, radius = w * 0.06f, center = Offset(w * 0.20f, y))
          drawLine(
            color = tint,
            start = Offset(w * 0.35f, y),
            end = Offset(w * 0.84f, y),
            strokeWidth = w * 0.10f,
            cap = StrokeCap.Round,
          )
        }
      }
      NavIconType.TROPHY -> {
        val cup = Path().apply {
          moveTo(w * 0.26f, h * 0.20f)
          lineTo(w * 0.74f, h * 0.20f)
          lineTo(w * 0.66f, h * 0.54f)
          lineTo(w * 0.34f, h * 0.54f)
          close()
        }
        drawPath(cup, color = tint, style = stroke)
        drawLine(tint, Offset(w * 0.50f, h * 0.54f), Offset(w * 0.50f, h * 0.76f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.32f, h * 0.78f), Offset(w * 0.68f, h * 0.78f), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
      }
      NavIconType.CLOUD -> {
        drawRoundRect(
          color = tint,
          topLeft = Offset(w * 0.16f, h * 0.36f),
          size = Size(w * 0.68f, h * 0.38f),
          cornerRadius = CornerRadius(w * 0.19f, w * 0.19f),
          style = stroke,
        )
        drawCircle(color = tint, radius = w * 0.16f, center = Offset(w * 0.44f, h * 0.36f), style = stroke)
      }
    }
  }
}
