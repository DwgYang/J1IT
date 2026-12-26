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

private val IdleFrames = listOf(
  R.drawable.cat_idle_0, R.drawable.cat_idle_1, R.drawable.cat_idle_2,
  R.drawable.cat_idle_3, R.drawable.cat_idle_4, R.drawable.cat_idle_5,
)
private val WalkFrames = listOf(
  R.drawable.cat_walk_0, R.drawable.cat_walk_1, R.drawable.cat_walk_2, R.drawable.cat_walk_3,
  R.drawable.cat_walk_4, R.drawable.cat_walk_5, R.drawable.cat_walk_6, R.drawable.cat_walk_7,
)
private val CheerFrames = listOf(
  R.drawable.cat_cheer_0, R.drawable.cat_cheer_1, R.drawable.cat_cheer_2, R.drawable.cat_cheer_3,
)
private val JumpFrames = listOf(
  R.drawable.cat_jump_0, R.drawable.cat_jump_1, R.drawable.cat_jump_2, R.drawable.cat_jump_3,
  R.drawable.cat_jump_4, R.drawable.cat_jump_5, R.drawable.cat_jump_6, R.drawable.cat_jump_7,
)
private val SadFrames = listOf(
  R.drawable.cat_sad_0, R.drawable.cat_sad_1, R.drawable.cat_sad_2, R.drawable.cat_sad_3,
  R.drawable.cat_sad_4, R.drawable.cat_sad_5, R.drawable.cat_sad_6, R.drawable.cat_sad_7,
)
private val PetFrames = listOf(
  R.drawable.cat_pet_0, R.drawable.cat_pet_1, R.drawable.cat_pet_2, R.drawable.cat_pet_3,
  R.drawable.cat_pet_4, R.drawable.cat_pet_5, R.drawable.cat_pet_6, R.drawable.cat_pet_7,
)
private val SleepFrames = listOf(
  R.drawable.cat_sleep_0, R.drawable.cat_sleep_1, R.drawable.cat_sleep_2, R.drawable.cat_sleep_3,
  R.drawable.cat_sleep_4, R.drawable.cat_sleep_5, R.drawable.cat_sleep_6, R.drawable.cat_sleep_7,
)

private val PetQuips = listOf(
  "Meow~ Vuốt nữa đi!",
  "Hôm nay ăn gì nè?",
  "Đói bụng quá chủ nhân!",
  "Gừ gừ... thích quá ♥",
  "Đi ăn nhớ gọi tui nha!",
)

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

  var mood by remember { mutableStateOf(CatMood.IDLE) }
  var facingRight by remember { mutableStateOf(true) }
  var bubbleText by remember { mutableStateOf<String?>(null) }
  var petTapTrigger by remember { mutableIntStateOf(0) }
  var frameIdx by remember { mutableIntStateOf(0) }

  val xFraction = remember { Animatable(0.14f) }

  // Frame ticker
  LaunchedEffect(mood) {
    frameIdx = 0
    val delayMs = when (mood) {
      CatMood.WALK -> 115L
      CatMood.JUMP -> 105L
      CatMood.CHEER -> 150L
      CatMood.PET -> 140L
      CatMood.SAD -> 170L
      CatMood.SLEEP -> 240L
      CatMood.IDLE -> 220L
    }
    while (true) {
      delay(delayMs)
      frameIdx++
    }
  }

  // React to wheel spinning
  LaunchedEffect(isWheelSpinning) {
    if (isWheelSpinning) {
      mood = CatMood.CHEER
      bubbleText = "Cố lên! Quay trúng món ngon nào!"
    } else if (mood == CatMood.CHEER) {
      mood = CatMood.IDLE
      bubbleText = null
    }
  }

  // React to app events (EAT, SKIP, QUEST, FED, COMBO)
  LaunchedEffect(catEvent?.id) {
    val ev = catEvent ?: return@LaunchedEffect
    when (ev.type) {
      CatEventType.EAT -> {
        mood = CatMood.JUMP
        bubbleText = "Yay! Đi ăn thôi! 🎉"
        delay(2600L)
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

  // React to user tapping / petting the cat directly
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

  // Autonomous roaming AI when idle
  LaunchedEffect(Unit) {
    while (true) {
      delay(Random.nextLong(2400L, 4200L))
      if (isWheelSpinning) continue
      if (mood == CatMood.IDLE || mood == CatMood.SLEEP) {
        val roll = Random.nextFloat()
        if (roll < 0.65f) {
          val target = Random.nextFloat() * 0.72f + 0.08f
          val dist = abs(target - xFraction.value)
          if (dist > 0.05f) {
            facingRight = target >= xFraction.value
            mood = CatMood.WALK
            val duration = (dist * 4500f).toInt().coerceIn(900, 3200)
            xFraction.animateTo(
              targetValue = target,
              animationSpec = tween(durationMillis = duration, easing = LinearEasing),
            )
            if (mood == CatMood.WALK) mood = CatMood.IDLE
          }
        } else if (roll < 0.85f && mood == CatMood.IDLE) {
          mood = CatMood.SLEEP
          delay(3500L)
          if (mood == CatMood.SLEEP) mood = CatMood.IDLE
        }
      }
    }
  }

  val activeFrames = when (mood) {
    CatMood.IDLE -> IdleFrames
    CatMood.WALK -> WalkFrames
    CatMood.CHEER -> CheerFrames
    CatMood.JUMP -> JumpFrames
    CatMood.SAD -> SadFrames
    CatMood.PET -> PetFrames
    CatMood.SLEEP -> SleepFrames
  }
  val resId = activeFrames[frameIdx % activeFrames.size]

  // Weather/fx animation for rain & hearts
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

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .height(106.dp),
    contentAlignment = Alignment.BottomStart,
  ) {
    val catSizeDp = 64.dp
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
              .widthIn(max = 185.dp)
              .padding(bottom = 2.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(colors.surface)
              .border(1.5.dp, colors.border, RoundedCornerShape(8.dp))
              .padding(horizontal = 7.dp, vertical = 3.dp),
          ) {
            Text(
              text = text,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              fontSize = 9.sp,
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
        // Rain cloud + falling drops when SAD
        if (mood == CatMood.SAD) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            // Little dark rain cloud on top
            drawRoundRect(
              color = Color(0xFF64748B),
              topLeft = Offset(size.width * 0.22f, 2f),
              size = Size(size.width * 0.56f, 11f),
            )
            // 5 falling raindrops
            for (i in 0 until 5) {
              val rx = size.width * (0.20f + i * 0.15f)
              val ry = 14f + ((fxPhase + i * 0.23f) % 1f) * (size.height - 18f)
              drawLine(
                color = Color(0xFF38BDF8),
                start = Offset(rx, ry),
                end = Offset(rx - 2f, ry + 7f),
                strokeWidth = 2.2f,
              )
            }
          }
        }

        // Floating hearts when PET or JUMP
        if (mood == CatMood.PET || mood == CatMood.JUMP) {
          Canvas(modifier = Modifier.fillMaxSize()) {
            val hy = size.height * 0.35f - fxPhase * 22f
            val alpha = (1f - fxPhase).coerceIn(0f, 1f)
            val hx = size.width * 0.72f
            drawCircle(
              color = PixelPalette.Coral.copy(alpha = alpha),
              radius = 4f,
              center = Offset(hx, hy),
            )
            drawCircle(
              color = PixelPalette.Coral.copy(alpha = alpha),
              radius = 4f,
              center = Offset(hx + 6f, hy),
            )
            drawRect(
              color = PixelPalette.Coral.copy(alpha = alpha),
              topLeft = Offset(hx - 1f, hy),
              size = Size(8f, 6f),
            )
          }
        }

        // Zzz when SLEEP
        if (mood == CatMood.SLEEP) {
          Text(
            text = if (fxPhase < 0.5f) "zZ" else "Zz",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp,
            color = colors.blue,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(top = 4.dp, end = 4.dp),
          )
        }

        val bitmap = ImageBitmap.imageResource(id = resId)
        Image(
          bitmap = bitmap,
          contentDescription = "Mèo đen Pixel",
          contentScale = ContentScale.Fit,
          filterQuality = FilterQuality.None,
          modifier = Modifier
            .size(catSizeDp)
            .graphicsLayer {
              scaleX = if (facingRight) 1f else -1f
            },
        )
      }
    }
  }
}
