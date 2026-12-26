package com.j1it.app.ui.wheel

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.j1it.app.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.delay

enum class CatMood {
  IDLE,
  WALK,
  CHEER,
  JUMP,
  SAD,
  PET,
  SLEEP,
}

enum class CatEventType {
  EAT,
  SKIP,
  QUEST_DONE,
  FED,
  COMBO,
}

data class CatEvent(
  val id: Int,
  val type: CatEventType,
)

private val IdleRawFrames = listOf(
  R.drawable.cat_idle_0, R.drawable.cat_idle_1, R.drawable.cat_idle_2,
  R.drawable.cat_idle_3, R.drawable.cat_idle_4, R.drawable.cat_idle_5,
)
// Natural breathing cycle followed by an occasional blink
private val IdleSequence = listOf(0, 1, 2, 1, 0, 1, 2, 1, 0, 3, 4, 5)

private val WalkRawFrames = listOf(
  R.drawable.cat_walk_0, R.drawable.cat_walk_1, R.drawable.cat_walk_2, R.drawable.cat_walk_3,
  R.drawable.cat_walk_4, R.drawable.cat_walk_5, R.drawable.cat_walk_6, R.drawable.cat_walk_7,
)
private val WalkSequence = listOf(0, 1, 2, 3, 4, 5, 6, 7)

private val CheerRawFrames = listOf(
  R.drawable.cat_cheer_0, R.drawable.cat_cheer_1, R.drawable.cat_cheer_2, R.drawable.cat_cheer_3,
)
private val CheerSequence = listOf(0, 1, 2, 1, 2, 3, 2, 1)

private val JumpRawFrames = listOf(
  R.drawable.cat_jump_0, R.drawable.cat_jump_1, R.drawable.cat_jump_2, R.drawable.cat_jump_3,
  R.drawable.cat_jump_4, R.drawable.cat_jump_5, R.drawable.cat_jump_6, R.drawable.cat_jump_7,
)
private val JumpSequence = listOf(0, 1, 2, 3, 4, 5, 6, 7)

private val SadRawFrames = listOf(
  R.drawable.cat_sad_0, R.drawable.cat_sad_1, R.drawable.cat_sad_2, R.drawable.cat_sad_3,
  R.drawable.cat_sad_4, R.drawable.cat_sad_5, R.drawable.cat_sad_6, R.drawable.cat_sad_7,
)
private val SadSequence = listOf(0, 1, 2, 3, 4, 5, 6, 7, 6, 7)

private val PetRawFrames = listOf(
  R.drawable.cat_pet_0, R.drawable.cat_pet_1, R.drawable.cat_pet_2, R.drawable.cat_pet_3,
  R.drawable.cat_pet_4, R.drawable.cat_pet_5, R.drawable.cat_pet_6, R.drawable.cat_pet_7,
)
private val PetSequence = listOf(0, 1, 2, 3, 4, 5, 6, 7, 6, 7)

private val SleepRawFrames = listOf(
  R.drawable.cat_sleep_0, R.drawable.cat_sleep_1, R.drawable.cat_sleep_2, R.drawable.cat_sleep_3,
  R.drawable.cat_sleep_4, R.drawable.cat_sleep_5, R.drawable.cat_sleep_6, R.drawable.cat_sleep_7,
)
private val SleepSequence = listOf(0, 1, 2, 3, 4, 5, 6, 7, 6, 5, 4, 3, 2, 1)

private val PetQuips = listOf(
  "Meow~ Vuốt nữa đi!",
  "Hôm nay ăn gì nè?",
  "Đói bụng quá chủ nhân!",
  "Gừ gừ... thích quá ♥",
  "Đi ăn nhớ gọi tui nha!",
)

@Composable
fun BlackCatAvatar(
  feedCount: Int,
  modifier: Modifier = Modifier,
) {
  val res = LocalContext.current.resources
  val bitmaps = remember(res) {
    IdleRawFrames.map { id -> ImageBitmap.imageResource(res, id) }
  }
  var step by remember { mutableIntStateOf(0) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(175L)
      step = (step + 1) % IdleSequence.size
    }
  }
  val frame = bitmaps[IdleSequence[step]]
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Image(
      bitmap = frame,
      contentDescription = "Mèo Đen",
      contentScale = ContentScale.Fit,
      filterQuality = FilterQuality.None,
      modifier = Modifier.fillMaxSize(),
    )
    if (feedCount >= 15) {
      Text(
        text = "👑",
        fontSize = 14.sp,
        modifier = Modifier.align(Alignment.TopCenter),
      )
    }
  }
}

@Composable
fun InteractiveBlackCatOverlay(
  isWheelSpinning: Boolean,
  catEvent: CatEvent?,
  onCatTapOpenPassport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalPixelColors.current
  val haptic = LocalHapticFeedback.current
  val density = LocalDensity.current
  val res = LocalContext.current.resources

  // Preload all 50 frames once in memory so transitions are 100% lag-free
  val bitmapBank = remember(res) {
    mapOf(
      CatMood.IDLE to IdleRawFrames.map { ImageBitmap.imageResource(res, it) },
      CatMood.WALK to WalkRawFrames.map { ImageBitmap.imageResource(res, it) },
      CatMood.CHEER to CheerRawFrames.map { ImageBitmap.imageResource(res, it) },
      CatMood.JUMP to JumpRawFrames.map { ImageBitmap.imageResource(res, it) },
      CatMood.SAD to SadRawFrames.map { ImageBitmap.imageResource(res, it) },
      CatMood.PET to PetRawFrames.map { ImageBitmap.imageResource(res, it) },
      CatMood.SLEEP to SleepRawFrames.map { ImageBitmap.imageResource(res, it) },
    )
  }

  var mood by remember { mutableStateOf(CatMood.IDLE) }
  var facingRight by remember { mutableStateOf(true) }
  var bubbleText by remember { mutableStateOf<String?>(null) }
  var petTapTrigger by remember { mutableIntStateOf(0) }
  var seqStep by remember { mutableIntStateOf(0) }

  val xFraction = remember { Animatable(0.10f) }

  // Smooth frame ticker tuned per mood
  LaunchedEffect(mood) {
    seqStep = 0
    val delayMs = when (mood) {
      CatMood.WALK -> 95L
      CatMood.JUMP -> 95L
      CatMood.CHEER -> 125L
      CatMood.PET -> 130L
      CatMood.SAD -> 145L
      CatMood.SLEEP -> 190L
      CatMood.IDLE -> 175L
    }
    while (true) {
      delay(delayMs)
      seqStep++
    }
  }

  LaunchedEffect(isWheelSpinning) {
    if (isWheelSpinning) {
      mood = CatMood.CHEER
      bubbleText = "Cố lên! Quay trúng món ngon nào!"
    } else if (mood == CatMood.CHEER) {
      mood = CatMood.IDLE
      bubbleText = null
    }
  }

  LaunchedEffect(catEvent?.id) {
    val ev = catEvent ?: return@LaunchedEffect
    when (ev.type) {
      CatEventType.EAT -> {
        mood = CatMood.JUMP
        bubbleText = "Yay! Đi ăn thôi! 🎉"
        delay(2400L)
      }
      CatEventType.SKIP -> {
        mood = CatMood.SAD
        bubbleText = "Huhu... Mưa ướt hết rồi ☔"
        delay(3200L)
      }
      CatEventType.QUEST_DONE -> {
        mood = CatMood.CHEER
        bubbleText = "Đỉnh quá! +1 Bánh cho tui! 🍪"
        delay(2400L)
      }
      CatEventType.FED -> {
        mood = CatMood.PET
        bubbleText = "Măm măm! Ngon tuyệt ♥"
        delay(2400L)
      }
      CatEventType.COMBO -> {
        mood = CatMood.CHEER
        bubbleText = "Đi chơi 3 tăng luôn hả? 🗺️"
        delay(2200L)
      }
    }
    if (!isWheelSpinning) {
      mood = CatMood.IDLE
      bubbleText = null
    }
  }

  LaunchedEffect(petTapTrigger) {
    if (petTapTrigger > 0 && !isWheelSpinning) {
      mood = CatMood.PET
      bubbleText = PetQuips[petTapTrigger % PetQuips.size]
      delay(2500L)
      if (!isWheelSpinning && mood == CatMood.PET) {
        mood = CatMood.IDLE
        bubbleText = null
      }
    }
  }

  // Natural autonomous roaming AI
  LaunchedEffect(Unit) {
    while (true) {
      delay(Random.nextLong(2600L, 4400L))
      if (isWheelSpinning) continue
      if (mood == CatMood.IDLE || mood == CatMood.SLEEP) {
        val roll = Random.nextFloat()
        if (roll < 0.65f) {
          val target = Random.nextFloat() * 0.62f + 0.06f
          val dist = abs(target - xFraction.value)
          if (dist > 0.06f) {
            facingRight = target >= xFraction.value
            mood = CatMood.WALK
            val duration = (dist * 4600f).toInt().coerceIn(950, 3100)
            xFraction.animateTo(
              targetValue = target,
              animationSpec = tween(durationMillis = duration, easing = LinearEasing),
            )
            if (mood == CatMood.WALK) mood = CatMood.IDLE
          }
        } else if (roll < 0.85f && mood == CatMood.IDLE) {
          mood = CatMood.SLEEP
          delay(3800L)
          if (mood == CatMood.SLEEP) mood = CatMood.IDLE
        }
      }
    }
  }

  val sequence = when (mood) {
    CatMood.IDLE -> IdleSequence
    CatMood.WALK -> WalkSequence
    CatMood.CHEER -> CheerSequence
    CatMood.JUMP -> JumpSequence
    CatMood.SAD -> SadSequence
    CatMood.PET -> PetSequence
    CatMood.SLEEP -> SleepSequence
  }
  val frameIndex = sequence[seqStep % sequence.size]
  val frames = bitmapBank[mood] ?: bitmapBank.getValue(CatMood.IDLE)
  val activeBitmap = frames[frameIndex.coerceIn(0, frames.lastIndex)]

  // Gentle vertical arc during JUMP apex frames
  val jumpArcPx = if (mood == CatMood.JUMP) {
    when (frameIndex) {
      2, 4 -> -14f
      3 -> -24f
      else -> 0f
    }
  } else {
    0f
  }

  val fxTransition = rememberInfiniteTransition(label = "catFx")
  val fxPhase by fxTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 800, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "catFxPhase",
  )

  // Doubled cat size: 128.dp
  val catSizeDp = 128.dp

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .height(170.dp),
    contentAlignment = Alignment.BottomStart,
  ) {
    val maxWidthPx = with(density) { (maxWidth - catSizeDp).toPx().coerceAtLeast(0f) }
    val offsetX = (xFraction.value * maxWidthPx).roundToInt()

    Column(
      modifier = Modifier.offset { IntOffset(offsetX, 0) },
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      AnimatedVisibility(
        visible = bubbleText != null,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        bubbleText?.let { text ->
          Box(
            modifier = Modifier
              .widthIn(max = 200.dp)
              .padding(bottom = 2.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(colors.surface)
              .border(1.5.dp, colors.border, RoundedCornerShape(10.dp))
              .padding(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Text(
              text = text,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              fontSize = 10.sp,
              color = colors.ink,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Box(
        modifier = Modifier
          .size(catSizeDp)
          .pointerInput(Unit) {
            detectTapGestures(
              onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                petTapTrigger++
              },
              onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onCatTapOpenPassport()
              },
            )
          },
        contentAlignment = Alignment.BottomCenter,
      ) {
        if (mood == CatMood.SAD) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            drawRoundRect(
              color = Color(0xFF64748B),
              topLeft = Offset(size.width * 0.22f, 4f),
              size = Size(size.width * 0.56f, 16f),
            )
            for (i in 0 until 6) {
              val rx = size.width * (0.18f + i * 0.13f)
              val ry = 22f + ((fxPhase + i * 0.21f) % 1f) * (size.height - 28f)
              drawLine(
                color = Color(0xFF38BDF8),
                start = Offset(rx, ry),
                end = Offset(rx - 3f, ry + 11f),
                strokeWidth = 3f,
              )
            }
          }
        }

        if (mood == CatMood.PET || mood == CatMood.JUMP) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val hy = size.height * 0.28f - fxPhase * 34f
            val alpha = (1f - fxPhase).coerceIn(0f, 1f)
            val hx = size.width * 0.74f
            drawCircle(
              color = PixelPalette.Coral.copy(alpha = alpha),
              radius = 5.5f,
              center = Offset(hx, hy),
            )
            drawCircle(
              color = PixelPalette.Coral.copy(alpha = alpha),
              radius = 5.5f,
              center = Offset(hx + 8f, hy),
            )
            drawRect(
              color = PixelPalette.Coral.copy(alpha = alpha),
              topLeft = Offset(hx - 1f, hy),
              size = Size(10f, 8f),
            )
          }
        }

        if (mood == CatMood.SLEEP) {
          Text(
            text = if (fxPhase < 0.5f) "zZ" else "Zz",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            color = colors.blue,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(top = 8.dp, end = 8.dp),
          )
        }

        Image(
          bitmap = activeBitmap,
          contentDescription = "Mèo Đen Pixel",
          contentScale = ContentScale.Fit,
          filterQuality = FilterQuality.None,
          modifier = Modifier
            .size(catSizeDp)
            .graphicsLayer {
              scaleX = if (facingRight) 1f else -1f
              translationY = jumpArcPx
            },
        )
      }
    }
  }
}
