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

/**
 * Retro pixel-art color palette. Replace or extend with custom sprite textures in `res/drawable-nodpi/`.
 */
object PixelPalette {
  val Background = Color(0xFFFFF6E5)
  val Surface = Color(0xFFFFFFFF)
  val CardBg = Color(0xFFFFEFC8)
  val Ink = Color(0xFF232230)
  val Gold = Color(0xFFFFCA3A)
  val Coral = Color(0xFFFF595E)
  val Teal = Color(0xFF2A9D8F)
  val Blue = Color(0xFF1982C4)
  val Purple = Color(0xFF6A4C93)
  val Orange = Color(0xFFF77F00)
  val Muted = Color(0xFF6D6875)
}

val PixelShape = RoundedCornerShape(3.dp)

/**
 * Crisp pixel-art container with solid ink border and hard-edged 3dp pixel drop-shadow.
 */
@Composable
fun PixelPanel(
  modifier: Modifier = Modifier,
  backgroundColor: Color = PixelPalette.Surface,
  borderColor: Color = PixelPalette.Ink,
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

/**
 * Retro pixel-art button with tactile border and hard shadow.
 */
@Composable
fun PixelButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = PixelPalette.Gold,
  contentColor: Color = PixelPalette.Ink,
  fontSize: TextUnit = 12.sp,
  contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
) {
  val bg = if (enabled) containerColor else Color(0xFFDAD5C9)
  val fg = if (enabled) contentColor else PixelPalette.Muted

  Box(
    modifier = modifier
      .drawBehind {
        val offsetPx = 2.5.dp.toPx()
        drawRect(
          color = PixelPalette.Ink,
          topLeft = Offset(offsetPx, offsetPx),
          size = size,
        )
      }
      .background(bg, PixelShape)
      .border(2.dp, PixelPalette.Ink, PixelShape)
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

/**
 * Compact pixel-art filter chip.
 */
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
  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = PixelShape,
    color = if (selected) selectedColor else PixelPalette.Surface,
    border = BorderStroke(1.5.dp, PixelPalette.Ink),
  ) {
    Box(
      modifier = Modifier.padding(contentPadding),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        color = PixelPalette.Ink,
        fontFamily = FontFamily.Monospace,
        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
        fontSize = fontSize,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

/**
 * Renders hand-drawn pixel-art PNG textures from `res/drawable-nodpi/` using nearest-neighbor
 * (`FilterQuality.None`) so pixel edges stay razor-sharp without blurry interpolation.
 */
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
