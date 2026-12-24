package com.j1it.app.ui.wheel

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.j1it.app.R
import com.j1it.app.data.GoogleSheetClient
import com.j1it.app.rust.Place
import com.j1it.app.rust.PlaceCategory
import com.j1it.app.rust.WheelCandidate
import com.j1it.app.sync.SignedInUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class ReactionType {
  CELEBRATE,
  DISAPPOINTED,
}

private val WheelSliceColors = listOf(
  PixelPalette.Coral,
  PixelPalette.Orange,
  PixelPalette.Teal,
  PixelPalette.Blue,
  PixelPalette.Purple,
  PixelPalette.Gold,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WheelScreen(
  sharedLink: String? = null,
  onSharedLinkConsumed: () -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: WheelViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current

  var showSheetDialog by remember { mutableStateOf(false) }
  var showAddPlaceDialog by remember { mutableStateOf(false) }
  var showPlacesSheet by remember { mutableStateOf(false) }
  var showAccountDialog by remember { mutableStateOf(false) }
  var showMenu by remember { mutableStateOf(false) }
  var listCategoryFilter by remember { mutableStateOf<PlaceCategory?>(null) }
  var listSearchQuery by remember { mutableStateOf("") }
  var localAlert by remember { mutableStateOf<String?>(null) }
  var activeReaction by remember { mutableStateOf<ReactionType?>(null) }
  var pendingEatPlace by remember { mutableStateOf<Place?>(null) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { results ->
    if (results.values.any { it }) {
      viewModel.refreshGpsLocation()
    }
  }

  val driveConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { res ->
    if (res.resultCode == Activity.RESULT_OK) {
      viewModel.onDriveConsentResult(res.data)
    } else {
      viewModel.clearDriveConsent()
    }
  }

  LaunchedEffect(Unit) {
    if (!LocationHelper.hasLocationPermission(context)) {
      locationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    }
  }

  LaunchedEffect(uiState.pendingDriveConsent) {
    val pending = uiState.pendingDriveConsent
    if (pending != null) {
      driveConsentLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
    }
  }

  LaunchedEffect(sharedLink) {
    if (!sharedLink.isNullOrBlank()) {
      if (GoogleSheetClient.isGoogleSheetUrl(sharedLink)) {
        viewModel.importSheet(sharedLink)
      } else {
        localAlert = "Link vừa chia sẻ không phải Google Sheet: $sharedLink"
      }
      onSharedLinkConsumed()
    }
  }

  LaunchedEffect(activeReaction) {
    val reaction = activeReaction ?: return@LaunchedEffect
    when (reaction) {
      ReactionType.CELEBRATE -> {
        delay(850L)
        val placeToOpen = pendingEatPlace
        pendingEatPlace = null
        activeReaction = null
        if (placeToOpen != null) {
          val err = openGoogleMapsDirections(context, placeToOpen)
          if (err != null) localAlert = err
        }
      }
      ReactionType.DISAPPOINTED -> {
        delay(650L)
        activeReaction = null
        viewModel.rejectCurrentCandidate()
      }
    }
  }

  val rotation = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()

  LaunchedEffect(uiState.spinTriggerId) {
    val index = uiState.pickedIndex
    val total = uiState.candidates.size
    if (uiState.spinTriggerId > 0 && index != null && total > 0) {
      val sliceSweep = 360f / total
      val sliceCenter = index * sliceSweep + sliceSweep / 2f
      val jitter = (Random.nextFloat() - 0.5f) * sliceSweep * 0.45f
      val desiredMod = (270f - (sliceCenter + jitter) + 360f) % 360f
      val currentMod = ((rotation.value % 360f) + 360f) % 360f
      val delta = ((desiredMod - currentMod) + 360f) % 360f
      val target = rotation.value + 360f * 6f + delta

      rotation.animateTo(
        targetValue = target,
        animationSpec = tween(
          durationMillis = 3200,
          easing = CubicBezierEasing(0.10f, 0.92f, 0.18f, 1f),
        ),
      )
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
      SoundFeedback.playWinPopup(uiState.soundEnabled)
      viewModel.onSpinAnimationFinished()
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = PixelPalette.Background,
    topBar = {
      CenterAlignedTopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = PixelPalette.CardBg,
          titleContentColor = PixelPalette.Ink,
        ),
        navigationIcon = {
          Box(modifier = Modifier.padding(start = 8.dp)) {
            Box(
              modifier = Modifier
                .size(36.dp)
                .background(PixelPalette.Surface, PixelShape)
                .border(1.5.dp, PixelPalette.Ink, PixelShape)
                .clickable { showMenu = true },
              contentAlignment = Alignment.Center,
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                  Box(
                    modifier = Modifier
                      .width(16.dp)
                      .height(2.dp)
                      .background(PixelPalette.Ink),
                  )
                }
              }
            }

            DropdownMenu(
              expanded = showMenu,
              onDismissRequest = { showMenu = false },
              modifier = Modifier
                .background(PixelPalette.CardBg)
                .border(2.dp, PixelPalette.Ink, PixelShape),
            ) {
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (uiState.isImportingSheet) "Đang tải Sheet..." else "Cập nhật Sheet",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = PixelPalette.Ink,
                  )
                },
                enabled = !uiState.isImportingSheet,
                onClick = {
                  showMenu = false
                  viewModel.importSheet(uiState.sheetUrl)
                },
              )
              DropdownMenuItem(
                text = {
                  Text(
                    text = "Đổi link Sheet",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = PixelPalette.Ink,
                  )
                },
                onClick = {
                  showMenu = false
                  showSheetDialog = true
                },
              )
              DropdownMenuItem(
                text = {
                  Text(
                    text = "Làm mới vòng quay",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = PixelPalette.Ink,
                  )
                },
                enabled = !uiState.isSpinning,
                onClick = {
                  showMenu = false
                  viewModel.resetWheel()
                  scope.launch { rotation.animateTo(0f, tween(350)) }
                },
              )
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (uiState.soundEnabled) "Âm thanh: Bật" else "Âm thanh: Tắt",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = PixelPalette.Ink,
                  )
                },
                onClick = {
                  showMenu = false
                  viewModel.toggleSound()
                },
              )
              DropdownMenuItem(
                text = {
                  val accountLabel = uiState.currentUser?.displayName?.let { "Google: $it" } ?: "Đăng nhập Google"
                  Text(
                    text = accountLabel,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = PixelPalette.Teal,
                  )
                },
                onClick = {
                  showMenu = false
                  showAccountDialog = true
                },
              )
            }
          }
        },
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            PixelSprite(
              resId = R.drawable.ic_launcher_art,
              contentDescription = "J1IT",
              modifier = Modifier
                .size(26.dp)
                .border(1.5.dp, PixelPalette.Ink, PixelShape),
            )
            Text(
              text = "J1IT",
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 18.sp,
            )
          }
        },
        actions = {
          TextButton(onClick = { showPlacesSheet = true }) {
            Text(
              text = "QUÁN (${uiState.allPlaces.size})",
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              color = PixelPalette.Ink,
              fontSize = 11.sp,
            )
          }
        },
      )
    },
    floatingActionButton = {
      Box(
        modifier = Modifier
          .size(56.dp)
          .drawBehind {
            val offset = 3.dp.toPx()
            drawRect(color = PixelPalette.Ink, topLeft = Offset(offset, offset), size = size)
          }
          .background(PixelPalette.Gold, PixelShape)
          .border(2.dp, PixelPalette.Ink, PixelShape)
          .clickable { showAddPlaceDialog = true },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "+",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 26.sp,
          color = PixelPalette.Ink,
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .drawBehind {
          // Subtle retro pixel dot-grid texture across the background.
          val step = 20.dp.toPx()
          val dotColor = PixelPalette.Ink.copy(alpha = 0.06f)
          var x = step / 2f
          while (x < size.width) {
            var y = step / 2f
            while (y < size.height) {
              drawRect(color = dotColor, topLeft = Offset(x, y), size = Size(3f, 3f))
              y += step
            }
            x += step
          }
        },
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        uiState.lastNavigatedPlace?.let { navPlace ->
          PixelPanel(
            modifier = Modifier.fillMaxWidth(),
            backgroundColor = Color(0xFFD8F3DC),
            shadowOffset = 2.dp,
            contentPadding = PaddingValues(10.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Bạn vừa mở chỉ đường tới \"${navPlace.name}\". Bạn đã đến ăn chưa?",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = PixelPalette.Ink,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelChip(
                  label = "Đã đến ✓",
                  selected = true,
                  selectedColor = PixelPalette.Teal.copy(alpha = 0.35f),
                  onClick = viewModel::confirmLastNavigatedVisited,
                )
                PixelChip(
                  label = "Chưa / Đổi ý",
                  selected = false,
                  onClick = viewModel::dismissLastNavigated,
                )
              }
            }
          }
        }

      WheelFilterPanel(
        selectedCategory = uiState.selectedCategory,
        maxRadiusKm = uiState.maxRadiusKm,
        onlyUnvisited = uiState.onlyUnvisited,
        hasRealGps = uiState.hasRealGps,
        isLocating = uiState.isLocating,
        onSelectCategory = viewModel::setCategory,
        onSelectRadius = viewModel::setRadiusKm,
        onToggleUnvisited = { viewModel.setOnlyUnvisited(!uiState.onlyUnvisited) },
        onRefreshGps = {
          if (LocationHelper.hasLocationPermission(context)) {
            viewModel.refreshGpsLocation()
          } else {
            locationPermissionLauncher.launch(
              arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
              )
            )
          }
        },
      )

      uiState.statusMessage?.let { msg ->
        PixelPanel(
          modifier = Modifier.fillMaxWidth(),
          backgroundColor = PixelPalette.CardBg,
          shadowOffset = 2.dp,
          contentPadding = PaddingValues(8.dp),
        ) {
          Text(
            text = msg,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = PixelPalette.Ink,
          )
        }
      }

      LuckyWheelWithCenterButton(
        candidates = uiState.candidates,
        rotationDegrees = rotation.value,
        isSpinning = uiState.isSpinning,
        onSpinClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          SoundFeedback.playSpinStart(uiState.soundEnabled)
          viewModel.spin()
        },
      )

      if (uiState.candidates.isEmpty() && !uiState.isImportingSheet) {
        PixelPanel(backgroundColor = PixelPalette.CardBg) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = if (uiState.allPlaces.isEmpty()) {
                "Chưa có quán nào. Hãy bấm + để nhập link Google Sheet."
              } else {
                "Không có quán nào khớp bộ lọc hoặc bạn đã bỏ qua hết."
              },
              fontFamily = FontFamily.Monospace,
              fontSize = 12.sp,
              color = PixelPalette.Ink,
            )
            if (uiState.excludedIds.isNotEmpty()) {
              PixelButton(
                text = "QUAY LẠI TỪ ĐẦU",
                onClick = viewModel::resetExclusions,
              )
            }
          }
        }
      }

        Spacer(modifier = Modifier.height(72.dp))
      }
    }
  }

  // Pop-up "ĂN" / "KHÔNG ĂN" when the wheel stops spinning.
  val result = uiState.pickedCandidate
  if (result != null && !uiState.isSpinning && activeReaction == null) {
    Dialog(
      onDismissRequest = {
        SoundFeedback.playDisappointed(uiState.soundEnabled)
        activeReaction = ReactionType.DISAPPOINTED
      },
    ) {
      EatOrSkipPopup(
        candidate = result,
        onSkip = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          SoundFeedback.playDisappointed(uiState.soundEnabled)
          activeReaction = ReactionType.DISAPPOINTED
        },
        onEat = {
          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          SoundFeedback.playCelebrate(uiState.soundEnabled)
          viewModel.onOpenedMapsForPlace(result.place)
          pendingEatPlace = result.place
          activeReaction = ReactionType.CELEBRATE
        },
        onShare = { sharePlaceText(context, result.place) },
        onOpenUrl = { url -> openExternalUrl(context, url) },
      )
    }
  }

  activeReaction?.let { reaction ->
    ReactionOverlay(type = reaction)
  }

  if (showPlacesSheet) {
    ModalBottomSheet(
      onDismissRequest = { showPlacesSheet = false },
      containerColor = PixelPalette.Background,
    ) {
      val query = listSearchQuery.trim().lowercase()
      val shownPlaces = uiState.allPlaces
        .filter { listCategoryFilter == null || it.category == listCategoryFilter }
        .filter {
          query.isEmpty() ||
            it.name.lowercase().contains(query) ||
            it.address.lowercase().contains(query) ||
            it.notes.orEmpty().lowercase().contains(query)
        }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
      ) {
        Text(
          text = "DANH SÁCH QUÁN (${shownPlaces.size}/${uiState.allPlaces.size})",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          color = PixelPalette.Ink,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = listSearchQuery,
          onValueChange = { listSearchQuery = it },
          label = { Text("Tìm tên quán, món ăn, địa chỉ...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PixelChip(
            label = "Tất cả",
            selected = listCategoryFilter == null,
            onClick = { listCategoryFilter = null },
          )
          PixelChip(
            label = "Quán ăn",
            selected = listCategoryFilter == PlaceCategory.FOOD,
            onClick = { listCategoryFilter = PlaceCategory.FOOD },
          )
          PixelChip(
            label = "Quán nước",
            selected = listCategoryFilter == PlaceCategory.HANGOUT,
            onClick = { listCategoryFilter = PlaceCategory.HANGOUT },
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .height(360.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(shownPlaces, key = { it.id }) { place ->
            val isVisited = place.notes.orEmpty().contains("Đã đến", ignoreCase = true)
            SavedPlaceRow(
              place = place,
              isVisited = isVisited,
              onToggleVisited = { viewModel.setPlaceVisited(place.id, !isVisited) },
              onDelete = { viewModel.deletePlace(place.id) },
            )
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showAddPlaceDialog) {
    AddPlaceManualDialog(
      onDismiss = { showAddPlaceDialog = false },
      onAdd = { name, addr, cat, review, dish ->
        viewModel.addPlaceManual(name, addr, cat, review, dish)
        showAddPlaceDialog = false
      },
    )
  }

  if (showSheetDialog) {
    ImportSheetDialog(
      currentUrl = uiState.sheetUrl,
      onDismiss = { showSheetDialog = false },
      onImport = { newUrl ->
        viewModel.importSheet(newUrl)
        showSheetDialog = false
      },
    )
  }

  if (showAccountDialog) {
    GoogleAccountDialog(
      user = uiState.currentUser,
      placeCount = uiState.allPlaces.size,
      isCloudBusy = uiState.isCloudBusy,
      authMessage = uiState.authMessage,
      onGoogleSignIn = { viewModel.signInGoogle(context) },
      onUploadCloud = viewModel::uploadToGoogleCloud,
      onRestoreCloud = viewModel::restoreFromGoogleCloud,
      onSignOut = viewModel::signOut,
      onDismiss = { showAccountDialog = false },
    )
  }

  val alertText = localAlert ?: uiState.errorMessage
  if (alertText != null) {
    AlertDialog(
      onDismissRequest = {
        localAlert = null
        viewModel.clearError()
      },
      confirmButton = {
        TextButton(
          onClick = {
            localAlert = null
            viewModel.clearError()
          },
        ) {
          Text("Đóng")
        }
      },
      title = { Text("Thông báo") },
      text = { Text(alertText) },
    )
  }
}

@Composable
private fun WheelFilterPanel(
  selectedCategory: PlaceCategory?,
  maxRadiusKm: Double,
  onlyUnvisited: Boolean,
  hasRealGps: Boolean,
  isLocating: Boolean,
  onSelectCategory: (PlaceCategory?) -> Unit,
  onSelectRadius: (Double) -> Unit,
  onToggleUnvisited: () -> Unit,
  onRefreshGps: () -> Unit,
) {
  PixelPanel(
    modifier = Modifier.fillMaxWidth(),
    backgroundColor = PixelPalette.CardBg,
    shadowOffset = 2.dp,
    contentPadding = PaddingValues(8.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PixelChip(
          label = "Tất cả",
          selected = selectedCategory == null,
          onClick = { onSelectCategory(null) },
          modifier = Modifier.weight(1f),
        )
        PixelChip(
          label = "Quán ăn",
          selected = selectedCategory == PlaceCategory.FOOD,
          onClick = { onSelectCategory(PlaceCategory.FOOD) },
          modifier = Modifier.weight(1f),
        )
        PixelChip(
          label = "Quán nước",
          selected = selectedCategory == PlaceCategory.HANGOUT,
          onClick = { onSelectCategory(PlaceCategory.HANGOUT) },
          modifier = Modifier.weight(1.1f),
        )
        PixelChip(
          label = "Chưa đi",
          selected = onlyUnvisited,
          onClick = onToggleUnvisited,
          selectedColor = PixelPalette.Coral.copy(alpha = 0.35f),
          modifier = Modifier.weight(1f),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        PixelChip(
          label = when {
            isLocating -> "GPS..."
            hasRealGps -> "GPS ✓"
            else -> "GPS"
          },
          selected = hasRealGps,
          onClick = onRefreshGps,
          selectedColor = Color(0xFFB7E4C7),
          modifier = Modifier.weight(1.05f),
        )
        listOf(2.0 to "2km", 5.0 to "5km", 10.0 to "10km", 0.0 to "Xa").forEach { (km, label) ->
          PixelChip(
            label = label,
            selected = maxRadiusKm == km,
            onClick = { onSelectRadius(km) },
            selectedColor = PixelPalette.Teal.copy(alpha = 0.35f),
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun LuckyWheelWithCenterButton(
  candidates: List<WheelCandidate>,
  rotationDegrees: Float,
  isSpinning: Boolean,
  onSpinClick: () -> Unit,
) {
  val textMeasurer = rememberTextMeasurer()
  val canSpin = !isSpinning && candidates.isNotEmpty()
  val fontSize = when {
    candidates.size > 28 -> 7.sp
    candidates.size > 18 -> 8.sp
    else -> 10.sp
  }
  val maxChars = when {
    candidates.size > 28 -> 8
    candidates.size > 18 -> 9
    else -> 11
  }

  // Pre-measure slice labels once per candidate list so 60fps rotation stays GPU-bound.
  val measuredLabels = remember(candidates, fontSize, maxChars) {
    candidates.map { candidate ->
      val label = candidate.place.name.let {
        if (it.length > maxChars) it.take(maxChars - 1) + "…" else it
      }
      textMeasurer.measure(
        text = label,
        style = TextStyle(
          color = Color.White,
          fontFamily = FontFamily.Monospace,
          fontSize = fontSize,
          fontWeight = FontWeight.ExtraBold,
        ),
      )
    }
  }

  Box(
    modifier = Modifier.size(310.dp),
    contentAlignment = Alignment.Center,
  ) {
    // Rotating wheel disc isolated onto a GPU graphicsLayer.
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer { rotationZ = rotationDegrees },
    ) {
      val diameter = size.minDimension - 22f
      val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
      val arcSize = Size(diameter, diameter)
      val radius = diameter / 2f
      val center = Offset(size.width / 2f, size.height / 2f)

      drawCircle(color = PixelPalette.Ink, radius = radius + 11f, center = center)
      drawCircle(color = PixelPalette.Gold, radius = radius + 7f, center = center)
      drawCircle(color = PixelPalette.Ink, radius = radius + 2f, center = center)

      // Arcade pixel rim lights around the bezel.
      val rimRadius = radius + 4.5f
      for (i in 0 until 16) {
        val angleRad = Math.toRadians(i * 22.5)
        val rx = center.x + (rimRadius * cos(angleRad)).toFloat()
        val ry = center.y + (rimRadius * sin(angleRad)).toFloat()
        drawCircle(
          color = if (i % 2 == 0) Color.White else PixelPalette.Coral,
          radius = 3.2f,
          center = Offset(rx, ry),
        )
      }

      if (candidates.isEmpty()) {
        drawArc(
          color = Color(0xFFDAD5C9),
          startAngle = 0f,
          sweepAngle = 360f,
          useCenter = true,
          topLeft = topLeft,
          size = arcSize,
        )
      } else {
        val sweep = 360f / candidates.size
        candidates.forEachIndexed { idx, _ ->
          val startAngle = idx * sweep
          drawArc(
            color = WheelSliceColors[idx % WheelSliceColors.size],
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
          )
          drawArc(
            color = PixelPalette.Ink,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 3f),
          )

          val midAngle = startAngle + sweep / 2f
          val measured = measuredLabels[idx]
          rotate(degrees = midAngle, pivot = center) {
            val textTopLeft = Offset(
              x = center.x + radius * 0.34f,
              y = center.y - measured.size.height / 2f,
            )
            drawText(textLayoutResult = measured, topLeft = textTopLeft)
          }
        }
      }
    }

    // Static top pointer arrow so it does not rotate with the disc.
    Canvas(modifier = Modifier.fillMaxSize()) {
      val cx = size.width / 2f
      val pointer = Path().apply {
        moveTo(cx, 28f)
        lineTo(cx - 16f, 2f)
        lineTo(cx + 16f, 2f)
        close()
      }
      drawPath(pointer, color = PixelPalette.Coral)
      drawPath(pointer, color = PixelPalette.Ink, style = Stroke(width = 4f))
    }

    Box(
      modifier = Modifier
        .size(84.dp)
        .clip(CircleShape)
        .background(if (canSpin) PixelPalette.Gold else Color(0xFFDAD5C9))
        .border(3.dp, PixelPalette.Ink, CircleShape)
        .clickable(enabled = canSpin, onClick = onSpinClick),
      contentAlignment = Alignment.Center,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = if (isSpinning) "..." else "QUAY",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          color = PixelPalette.Ink,
        )
        Text(
          text = "${candidates.size}",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          fontSize = 10.sp,
          color = PixelPalette.Ink,
        )
      }
    }
  }
}

@Composable
private fun EatOrSkipPopup(
  candidate: WheelCandidate,
  onSkip: () -> Unit,
  onEat: () -> Unit,
  onShare: () -> Unit,
  onOpenUrl: (String) -> Unit,
) {
  val kindLabel = if (candidate.place.category == PlaceCategory.HANGOUT) "Quán nước" else "Quán ăn"
  val distanceLabel = if (candidate.distanceKm >= 0.0) {
    String.format(java.util.Locale.US, " • %.2f km", candidate.distanceKm)
  } else {
    ""
  }

  PixelPanel(
    modifier = Modifier.fillMaxWidth(),
    backgroundColor = PixelPalette.CardBg,
    contentPadding = PaddingValues(16.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(PixelPalette.Gold, PixelShape)
          .border(2.dp, PixelPalette.Ink, PixelShape)
          .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "★ CHỐT QUÁN NÀY NHÉ! ★",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 11.sp,
          color = PixelPalette.Ink,
        )
      }
      Text(
        text = "$kindLabel$distanceLabel",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = PixelPalette.Teal,
      )
      Text(
        text = candidate.place.name,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp,
        color = PixelPalette.Ink,
      )
      Text(
        text = "Địa chỉ: ${candidate.place.address}",
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        color = PixelPalette.Ink,
      )
      candidate.place.notes?.let { notes ->
        Text(
          text = notes,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = PixelPalette.Muted,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        candidate.place.tiktokUrl?.let { rawReview ->
          val isHttpUrl = rawReview.startsWith("http://") || rawReview.startsWith("https://")
          val targetUrl = if (isHttpUrl) {
            rawReview
          } else {
            "https://www.tiktok.com/search?q=${Uri.encode("${candidate.place.name} ${candidate.place.address}")}"
          }
          val label = if (isHttpUrl) "Link Review ↗" else "Tìm Review ↗"
          PixelChip(
            label = label,
            selected = true,
            selectedColor = PixelPalette.Gold.copy(alpha = 0.65f),
            onClick = { onOpenUrl(targetUrl) },
          )
        }
        PixelChip(
          label = "Chia sẻ ↗",
          selected = false,
          onClick = onShare,
        )
      }
      candidate.place.tiktokUrl?.takeIf {
        it.startsWith("http://") || it.startsWith("https://")
      }?.let { httpUrl ->
        Text(
          text = httpUrl,
          fontFamily = FontFamily.Monospace,
          fontSize = 10.sp,
          color = PixelPalette.Blue,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.clickable { onOpenUrl(httpUrl) },
        )
      }

      Spacer(modifier = Modifier.height(4.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PixelButton(
          text = "KHÔNG ĂN",
          onClick = onSkip,
          modifier = Modifier.weight(1f),
          containerColor = PixelPalette.Surface,
        )
        PixelButton(
          text = "ĂN (CHỈ ĐƯỜNG)",
          onClick = onEat,
          modifier = Modifier.weight(1f),
          containerColor = PixelPalette.Teal,
          contentColor = Color.White,
        )
      }
    }
  }
}

@Composable
private fun ReactionOverlay(type: ReactionType) {
  val progress = remember { Animatable(0f) }
  LaunchedEffect(type) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = if (type == ReactionType.CELEBRATE) 800 else 600),
    )
  }

  val particles = remember(type) {
    List(26) { idx ->
      Triple(
        (idx * 37 % 100) / 100f,
        0.1f + (idx * 19 % 50) / 100f,
        WheelSliceColors[idx % WheelSliceColors.size],
      )
    }
  }

  Dialog(onDismissRequest = {}) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(210.dp),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val t = progress.value
        particles.forEach { (xFrac, speed, color) ->
          val x = xFrac * size.width
          val y = ((t * (1.2f + speed)) % 1.1f) * size.height
          val particleColor = if (type == ReactionType.CELEBRATE) color else PixelPalette.Blue
          val sz = if (type == ReactionType.CELEBRATE) 14f else 10f
          drawRect(
            color = particleColor,
            topLeft = Offset(x, y),
            size = Size(sz, if (type == ReactionType.CELEBRATE) sz else sz * 1.8f),
          )
        }
      }

      PixelPanel(
        backgroundColor = if (type == ReactionType.CELEBRATE) PixelPalette.Gold else PixelPalette.CardBg,
        contentPadding = PaddingValues(18.dp),
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = if (type == ReactionType.CELEBRATE) "CHÚC MỪNG!" else "TIẾC QUÁ...",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 20.sp,
            color = PixelPalette.Ink,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = if (type == ReactionType.CELEBRATE) {
              "Đang mở Google Maps đi ăn thôi! 🎉"
            } else {
              "Quay lại chọn quán khác nào! 😢"
            },
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = PixelPalette.Ink,
          )
        }
      }
    }
  }
}

@Composable
private fun SavedPlaceRow(
  place: Place,
  isVisited: Boolean,
  onToggleVisited: () -> Unit,
  onDelete: () -> Unit,
) {
  val kind = if (place.category == PlaceCategory.HANGOUT) "Quán nước" else "Quán ăn"
  PixelPanel(
    modifier = Modifier.fillMaxWidth(),
    backgroundColor = PixelPalette.Surface,
    shadowOffset = 2.dp,
    contentPadding = PaddingValues(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${place.name} ($kind)",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          color = PixelPalette.Ink,
        )
        Text(
          text = place.address,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = PixelPalette.Muted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        place.notes?.let { notes ->
          Text(
            text = notes,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = PixelPalette.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(modifier = Modifier.width(6.dp))
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PixelChip(
          label = if (isVisited) "Đã đến ✓" else "Chưa đi",
          selected = isVisited,
          selectedColor = Color(0xFFB7E4C7),
          onClick = onToggleVisited,
        )
        TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
          Text(
            text = "XÓA",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = PixelPalette.Coral,
          )
        }
      }
    }
  }
}

@Composable
private fun AddPlaceManualDialog(
  onDismiss: () -> Unit,
  onAdd: (String, String, PlaceCategory, String?, String?) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var address by remember { mutableStateOf("") }
  var dish by remember { mutableStateOf("") }
  var reviewUrl by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(PlaceCategory.FOOD) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Thêm quán mới") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Tên quán *") },
          singleLine = true,
        )
        OutlinedTextField(
          value = address,
          onValueChange = { address = it },
          label = { Text("Địa chỉ *") },
          singleLine = true,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PixelChip(
            label = "Quán ăn",
            selected = category == PlaceCategory.FOOD,
            onClick = { category = PlaceCategory.FOOD },
          )
          PixelChip(
            label = "Quán nước",
            selected = category == PlaceCategory.HANGOUT,
            onClick = { category = PlaceCategory.HANGOUT },
          )
        }
        OutlinedTextField(
          value = dish,
          onValueChange = { dish = it },
          label = { Text("Món ăn / ghi chú (tùy chọn)") },
          singleLine = true,
        )
        OutlinedTextField(
          value = reviewUrl,
          onValueChange = { reviewUrl = it },
          label = { Text("Link review TikTok/FB (tùy chọn)") },
          singleLine = true,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onAdd(name, address, category, reviewUrl, dish) },
        enabled = name.isNotBlank() && address.isNotBlank(),
      ) {
        Text("Lưu")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

@Composable
private fun ImportSheetDialog(
  currentUrl: String,
  onDismiss: () -> Unit,
  onImport: (String) -> Unit,
) {
  var sheetUrl by remember(currentUrl) { mutableStateOf(currentUrl) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Nhập link Google Sheet") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "Dán link Google Sheet (cần bật quyền 'Ai có đường liên kết đều có thể xem') hoặc dùng nút Chia sẻ từ Google Sheets sang J1IT.",
          style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
          value = sheetUrl,
          onValueChange = { sheetUrl = it },
          label = { Text("Link Google Sheet") },
          maxLines = 3,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onImport(sheetUrl) },
        enabled = sheetUrl.isNotBlank(),
      ) {
        Text("Tải vào vòng quay")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Hủy") }
    },
  )
}

@Composable
private fun GoogleAccountDialog(
  user: SignedInUser?,
  placeCount: Int,
  isCloudBusy: Boolean,
  authMessage: String?,
  onGoogleSignIn: () -> Unit,
  onUploadCloud: () -> Unit,
  onRestoreCloud: () -> Unit,
  onSignOut: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tài khoản & Google Cloud") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (user == null) {
          Text(
            text = "Đăng nhập Google để tải dữ liệu quán ($placeCount quán) lên Google Drive Cloud của bạn.",
            style = MaterialTheme.typography.bodyMedium,
          )
          Button(
            onClick = onGoogleSignIn,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Đăng nhập bằng Google")
          }
        } else {
          Text(
            text = "Tài khoản: ${user.displayName}",
            fontWeight = FontWeight.Bold,
          )
          user.email?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall)
          }
          Button(
            onClick = onUploadCloud,
            enabled = !isCloudBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(if (isCloudBusy) "Đang xử lý..." else "Tải lên Google Cloud ($placeCount quán)")
          }
          OutlinedButton(
            onClick = onRestoreCloud,
            enabled = !isCloudBusy,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Khôi phục từ Google Cloud")
          }
          OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("Đăng xuất")
          }
        }
        authMessage?.let { msg ->
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Đóng") }
    },
  )
}

private fun openGoogleMapsDirections(context: Context, place: Place): String? {
  val pm = context.packageManager
  val query = if (place.address.equals(place.name, ignoreCase = true)) {
    place.address
  } else {
    "${place.name}, ${place.address}"
  }
  val encoded = Uri.encode(query)

  val navUri = Uri.parse("google.navigation:q=$encoded")
  val navIntent = Intent(Intent.ACTION_VIEW, navUri).setPackage("com.google.android.apps.maps")
  if (navIntent.resolveActivity(pm) != null && runCatching { context.startActivity(navIntent) }.isSuccess) {
    return null
  }

  val geoUri = Uri.parse("geo:0,0?q=$encoded")
  val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
  if (geoIntent.resolveActivity(pm) != null && runCatching { context.startActivity(geoIntent) }.isSuccess) {
    return null
  }

  val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$encoded")
  val webIntent = Intent(Intent.ACTION_VIEW, webUri)
  return if (runCatching { context.startActivity(webIntent) }.isSuccess) {
    null
  } else {
    "Không tìm thấy Google Maps hoặc trình duyệt để mở chỉ đường."
  }
}

private fun openExternalUrl(context: Context, url: String) {
  runCatching {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
  }
}

private fun sharePlaceText(context: Context, place: Place) {
  val reviewLine = place.tiktokUrl
    ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    ?.let { "\nReview: $it" }
    .orEmpty()
  val text = "Hôm nay đi ${place.name}!\nĐịa chỉ: ${place.address}$reviewLine"
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_TEXT, text)
  }
  runCatching {
    context.startActivity(Intent.createChooser(intent, "Chia sẻ địa điểm"))
  }
}
