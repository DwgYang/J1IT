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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class J1itThemeColors(
  val background: Color,
  val surface: Color,
  val surfaceElevated: Color,
  val ink: Color,
  val muted: Color,
  val border: Color,
  val primary: Color = Color(0xFFFF5A5F),
  val amber: Color = Color(0xFFFFB703),
  val mint: Color = Color(0xFF10B981),
  val indigo: Color = Color(0xFF6366F1),
  val sky: Color = Color(0xFF0EA5E9),
  val danger: Color = Color(0xFFEF4444),
)

val LightJ1itColors = J1itThemeColors(
  background = Color(0xFFF8F6F2),
  surface = Color(0xFFFFFFFF),
  surfaceElevated = Color(0xFFF1EDE6),
  ink = Color(0xFF18181B),
  muted = Color(0xFF71717A),
  border = Color(0xFFE4DFD5),
)

val DarkJ1itColors = J1itThemeColors(
  background = Color(0xFF0F1117),
  surface = Color(0xFF1A1D27),
  surfaceElevated = Color(0xFF242836),
  ink = Color(0xFFF4F4F5),
  muted = Color(0xFFA1A1AA),
  border = Color(0xFF2C3142),
)

val LocalJ1itColors = compositionLocalOf { LightJ1itColors }

val BentoCardShape = RoundedCornerShape(20.dp)
val BentoPillShape = RoundedCornerShape(50)

@Composable
fun BentoCard(
  modifier: Modifier = Modifier,
  backgroundColor: Color = LocalJ1itColors.current.surface,
  borderColor: Color = LocalJ1itColors.current.border,
  elevation: Dp = 4.dp,
  contentPadding: PaddingValues = PaddingValues(16.dp),
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier = modifier
      .shadow(elevation = elevation, shape = BentoCardShape, clip = false)
      .clip(BentoCardShape)
      .background(backgroundColor)
      .border(1.dp, borderColor, BentoCardShape)
      .padding(contentPadding),
    content = content,
  )
}

@Composable
fun BentoButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = LocalJ1itColors.current.primary,
  contentColor: Color = Color.White,
  fontSize: TextUnit = 13.sp,
) {
  val colors = LocalJ1itColors.current
  val haptic = LocalHapticFeedback.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed && enabled) 0.95f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "bentoBtnScale",
  )

  val bg = if (enabled) containerColor else colors.surfaceElevated
  val fg = if (enabled) contentColor else colors.muted

  Box(
    modifier = modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .shadow(if (enabled) 4.dp else 0.dp, RoundedCornerShape(14.dp))
      .clip(RoundedCornerShape(14.dp))
      .background(bg)
      .clickable(
        interactionSource = interactionSource,
        indication = null,
        enabled = enabled,
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onClick()
        },
      )
      .padding(horizontal = 14.dp, vertical = 11.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      color = fg,
      fontWeight = FontWeight.Bold,
      fontSize = fontSize,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun BentoChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selectedColor: Color = LocalJ1itColors.current.ink,
  selectedTextColor: Color = LocalJ1itColors.current.surface,
  fontSize: TextUnit = 12.sp,
) {
  val colors = LocalJ1itColors.current
  val haptic = LocalHapticFeedback.current
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val scale by animateFloatAsState(
    targetValue = if (isPressed) 0.93f else 1f,
    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
    label = "bentoChipScale",
  )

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
    shape = BentoPillShape,
    color = if (selected) selectedColor else colors.surface,
    border = BorderStroke(1.dp, if (selected) selectedColor else colors.border),
    shadowElevation = if (selected) 2.dp else 0.dp,
  ) {
    Box(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        color = if (selected) selectedTextColor else colors.ink,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        fontSize = fontSize,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

@Composable
fun BentoProgressBar(
  progress: Float,
  modifier: Modifier = Modifier,
  fillColor: Color = LocalJ1itColors.current.mint,
  height: Dp = 10.dp,
) {
  val colors = LocalJ1itColors.current
  val animatedFraction by animateFloatAsState(
    targetValue = progress.coerceIn(0f, 1f),
    animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
    label = "bentoXpBar",
  )

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .clip(BentoPillShape)
      .background(colors.surfaceElevated),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth(animatedFraction)
        .fillMaxHeight()
        .clip(BentoPillShape)
        .background(
          Brush.horizontalGradient(
            listOf(fillColor, colors.amber),
          )
        ),
    )
  }
}

@Composable
fun BentoModal(
  title: String,
  onDismiss: () -> Unit,
  accentColor: Color = LocalJ1itColors.current.primary,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = LocalJ1itColors.current
  val anim = remember { Animatable(0.86f) }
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
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .graphicsLayer {
          scaleX = anim.value
          scaleY = anim.value
          alpha = ((anim.value - 0.86f) / 0.14f).coerceIn(0.2f, 1f)
        }
        .shadow(16.dp, BentoCardShape)
        .clip(BentoCardShape)
        .background(colors.surface)
        .border(1.dp, colors.border, BentoCardShape),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Box(
              modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accentColor),
            )
            Text(
              text = title,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 16.sp,
              color = colors.ink,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(CircleShape)
              .background(colors.surfaceElevated)
              .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "✕",
              fontWeight = FontWeight.Bold,
              fontSize = 12.sp,
              color = colors.muted,
            )
          }
        }
        content()
      }
    }
  }
}

@Composable
fun CrispAppLogo(
  @DrawableRes resId: Int,
  contentDescription: String?,
  modifier: Modifier = Modifier,
) {
  val bitmap = ImageBitmap.imageResource(id = resId)
  Image(
    bitmap = bitmap,
    contentDescription = contentDescription,
    modifier = modifier.clip(RoundedCornerShape(10.dp)),
    contentScale = ContentScale.Crop,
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
  Canvas(modifier = modifier.size(22.dp)) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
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
        // 3 connected route nodes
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
