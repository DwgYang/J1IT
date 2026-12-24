package com.j1it.app.ui.wheel

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

val PixelShape = RoundedCornerShape(3.dp)

@Composable
fun PixelPanel(
  modifier: Modifier = Modifier,
  backgroundColor: Color = LocalPixelColors.current.surface,
  borderColor: Color = LocalPixelColors.current.border,
  shadowOffset: Dp = 3.dp,
  contentPadding: PaddingValues = PaddingValues(12.dp),
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier = modifier
      .drawBehind {
        val offsetPx = shadowOffset.toPx()
        drawRect(
          color = borderColor,
          topLeft = Offset(offsetPx, offsetPx),
          size = size,
        )
      }
      .background(backgroundColor, PixelShape)
      .border(2.dp, borderColor, PixelShape)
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
  contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
) {
  val colors = LocalPixelColors.current
  val bg = if (enabled) containerColor else colors.muted.copy(alpha = 0.35f)
  val fg = if (enabled) contentColor else colors.muted

  Box(
    modifier = modifier
      .drawBehind {
        val offsetPx = 2.5.dp.toPx()
        drawRect(
          color = colors.border,
          topLeft = Offset(offsetPx, offsetPx),
          size = size,
        )
      }
      .background(bg, PixelShape)
      .border(2.dp, colors.border, PixelShape)
      .clickable(enabled = enabled, onClick = onClick)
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
  contentPadding: PaddingValues = PaddingValues(horizontal = 7.dp, vertical = 5.dp),
) {
  val colors = LocalPixelColors.current
  val textColor = if (selected && selectedColor == PixelPalette.Gold) {
    Color(0xFF232230)
  } else {
    colors.ink
  }

  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = PixelShape,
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
    modifier = modifier,
    contentScale = contentScale,
    filterQuality = FilterQuality.None,
  )
}
