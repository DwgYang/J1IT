package com.j1it.app.ui.wheel

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.j1it.app.sync.ReminderScheduler
import com.j1it.app.sync.SheetProfile
import com.j1it.app.sync.SignedInUser
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ReactionType {
  CELEBRATE,
  DISAPPOINTED,
}

private enum class BottomNavTab {
  COMBO,
  PLACES,
  WHEEL,
  PASSPORT,
  SHEET_CLOUD,
}

private val WheelSliceColors = listOf(
  PixelPalette.Coral,
  PixelPalette.Orange,
  PixelPalette.Teal,
  PixelPalette.Blue,
  PixelPalette.Purple,
  PixelPalette.Gold,
)

@Composable
fun WheelScreen(
  sharedLink: String? = null,
  onSharedLinkConsumed: () -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: WheelViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val pixelColors = if (uiState.isDarkMode) DarkPixelColors else LightPixelColors

  CompositionLocalProvider(LocalPixelColors provides pixelColors) {
    WheelScreenContent(
      uiState = uiState,
      sharedLink = sharedLink,
      onSharedLinkConsumed = onSharedLinkConsumed,
      viewModel = viewModel,
      modifier = modifier,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WheelScreenContent(
  uiState: WheelUiState,
  sharedLink: String?,
  onSharedLinkConsumed: () -> Unit,
  viewModel: WheelViewModel,
  modifier: Modifier = Modifier,
) {
  val colors = LocalPixelColors.current
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current

  var activeTab by remember { mutableStateOf(BottomNavTab.WHEEL) }
  var showAddPlaceDialog by remember { mutableStateOf(false) }
  var showMenu by remember { mutableStateOf(false) }
  var ratingTargetPlace by remember { mutableStateOf<Place?>(null) }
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

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    if (granted) {
      viewModel.setReminderEnabled(true)
    } else {
      localAlert = "Bạn cần cấp quyền Thông báo để bật nhắc giờ ăn."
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

  val sheetsConsentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult(),
  ) { res ->
    if (res.resultCode == Activity.RESULT_OK) {
      viewModel.onSheetsConsentResult(res.data)
    } else {
      viewModel.clearSheetsConsent()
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

  LaunchedEffect(uiState.pendingSheetsConsent) {
    val pending = uiState.pendingSheetsConsent
    if (pending != null) {
      sheetsConsentLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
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
    containerColor = colors.background,
    topBar = {
      CenterAlignedTopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = colors.cardBg,
          titleContentColor = colors.ink,
        ),
        navigationIcon = {
          Box(modifier = Modifier.padding(start = 8.dp)) {
            Box(
              modifier = Modifier
                .size(36.dp)
                .background(colors.surface, PixelShape)
                .border(1.5.dp, colors.border, PixelShape)
                .clickable { showMenu = true },
              contentAlignment = Alignment.Center,
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) {
                  Box(
                    modifier = Modifier
                      .width(16.dp)
                      .height(2.dp)
                      .background(colors.ink),
                  )
                }
              }
            }

            DropdownMenu(
              expanded = showMenu,
              onDismissRequest = { showMenu = false },
              modifier = Modifier
                .background(colors.cardBg)
                .border(2.dp, colors.border, PixelShape),
            ) {
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (uiState.isImportingSheet) "Đang tải Sheet..." else "Cập nhật Sheet",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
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
                    text = "Làm mới vòng quay",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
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
                    color = colors.ink,
                  )
                },
                onClick = {
                  showMenu = false
                  viewModel.toggleSound()
                },
              )
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (uiState.isReminderEnabled) "Nhắc giờ ăn: Bật ⏰" else "Nhắc giờ ăn: Tắt",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                  )
                },
                onClick = {
                  showMenu = false
                  if (uiState.isReminderEnabled) {
                    viewModel.setReminderEnabled(false)
                  } else if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !ReminderScheduler.hasNotificationPermission(context)
                  ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                  } else {
                    viewModel.setReminderEnabled(true)
                  }
                },
              )
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (uiState.isDarkMode) "Giao diện: Tối 🌙" else "Giao diện: Sáng ☀",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = colors.ink,
                  )
                },
                onClick = {
                  showMenu = false
                  viewModel.toggleDarkMode()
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
                .border(1.5.dp, colors.border, PixelShape),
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
          Box(modifier = Modifier.padding(end = 8.dp)) {
            PixelChip(
              label = "+ THÊM",
              selected = true,
              selectedColor = colors.gold,
              onClick = { showAddPlaceDialog = true },
            )
          }
        },
      )
    },
    bottomBar = {
      PixelBottomNavBar(
        activeTab = activeTab,
        placeCount = uiState.allPlaces.size,
        level = 1 + uiState.questXp / 100,
        onSelectTab = { tab ->
          activeTab = tab
          if (tab == BottomNavTab.COMBO && uiState.comboTour.isEmpty()) {
            viewModel.spinComboTour()
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .drawBehind {
          val step = 20.dp.toPx()
          val dotColor = colors.ink.copy(alpha = 0.06f)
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
      AnimatedContent(
        targetState = activeTab,
        transitionSpec = {
          (fadeIn(tween(180)) togetherWith fadeOut(tween(140)))
        },
        label = "bottomTabSwitch",
      ) { tab ->
        when (tab) {
        BottomNavTab.WHEEL -> {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            AnimatedVisibility(
              visible = uiState.lastNavigatedPlace != null,
              enter = fadeIn() + expandVertically(),
              exit = fadeOut() + shrinkVertically(),
            ) {
              uiState.lastNavigatedPlace?.let { navPlace ->
                PixelPanel(
                  modifier = Modifier.fillMaxWidth(),
                  backgroundColor = colors.cardBg,
                  shadowOffset = 2.dp,
                  contentPadding = PaddingValues(10.dp),
                ) {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      text = "Bạn vừa mở chỉ đường tới \"${navPlace.name}\". Bạn đã đến ăn chưa?",
                      fontFamily = FontFamily.Monospace,
                      fontWeight = FontWeight.Bold,
                      fontSize = 11.sp,
                      color = colors.ink,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      PixelChip(
                        label = "Đã đến & Đánh giá ★",
                        selected = true,
                        selectedColor = colors.teal.copy(alpha = 0.35f),
                        onClick = { ratingTargetPlace = navPlace },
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
            }

            WheelFilterPanel(
              selectedCategory = uiState.selectedCategory,
              selectedTag = uiState.selectedTag,
              availableTags = uiState.availableTags,
              maxRadiusKm = uiState.maxRadiusKm,
              onlyUnvisited = uiState.onlyUnvisited,
              excludedCount = uiState.excludedIds.size,
              hasRealGps = uiState.hasRealGps,
              isLocating = uiState.isLocating,
              onSelectCategory = viewModel::setCategory,
              onSelectTag = viewModel::setTagFilter,
              onSelectRadius = viewModel::setRadiusKm,
              onToggleUnvisited = { viewModel.setOnlyUnvisited(!uiState.onlyUnvisited) },
              onResetExclusions = viewModel::resetExclusions,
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

            AnimatedVisibility(
              visible = uiState.statusMessage != null,
              enter = fadeIn() + expandVertically(),
              exit = fadeOut() + shrinkVertically(),
            ) {
              uiState.statusMessage?.let { msg ->
                PixelPanel(
                  modifier = Modifier.fillMaxWidth(),
                  backgroundColor = colors.cardBg,
                  shadowOffset = 2.dp,
                  contentPadding = PaddingValues(8.dp),
                ) {
                  Text(
                    text = msg,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = colors.ink,
                  )
                }
              }
            }

            LuckyWheelWithCenterButton(
              candidates = uiState.candidates,
              rotationProvider = { rotation.value },
              isSpinning = uiState.isSpinning,
              onSpinClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                SoundFeedback.playSpinStart(uiState.soundEnabled)
                viewModel.spin()
              },
            )

            if (uiState.candidates.isEmpty() && !uiState.isImportingSheet) {
              PixelPanel(backgroundColor = colors.cardBg) {
                Column(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = if (uiState.allPlaces.isEmpty()) {
                      "Chưa có quán nào. Hãy mở tab Sheet bên dưới để nạp."
                    } else {
                      "Không có quán nào khớp bộ lọc hoặc bạn đã bỏ qua hết."
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = colors.ink,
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
          }
        }

        BottomNavTab.COMBO -> {
          ComboTabView(
            stops = uiState.comboTour,
            onSpinCombo = viewModel::spinComboTour,
            onRerollStep = viewModel::rerollComboStep,
            onOpenMaps = { place ->
              val err = openGoogleMapsDirections(context, place)
              if (err != null) localAlert = err
            },
            onShareCombo = { shareComboTour(context, uiState.comboTour) },
          )
        }

        BottomNavTab.PLACES -> {
          PlacesTabView(
            allPlaces = uiState.allPlaces,
            excludedIds = uiState.excludedIds,
            searchQuery = listSearchQuery,
            onSearchChange = { listSearchQuery = it },
            categoryFilter = listCategoryFilter,
            onCategoryFilterChange = { listCategoryFilter = it },
            onToggleBan = viewModel::toggleBanPlace,
            onToggleVisited = { place, isVisited ->
              if (isVisited) {
                viewModel.setPlaceVisited(place.id, false)
              } else {
                ratingTargetPlace = place
              }
            },
            onDelete = viewModel::deletePlace,
            onAddPlace = { showAddPlaceDialog = true },
          )
        }

        BottomNavTab.PASSPORT -> {
          PassportTabView(
            allPlaces = uiState.allPlaces,
            questXp = uiState.questXp,
            questsDone = uiState.questsDone,
            comboCount = uiState.comboCount,
            onOpenMaps = { place ->
              val err = openGoogleMapsDirections(context, place)
              if (err != null) localAlert = err
            },
          )
        }

        BottomNavTab.SHEET_CLOUD -> {
          SheetCloudTabView(
            currentUrl = uiState.sheetUrl,
            profiles = uiState.sheetProfiles,
            isImportingSheet = uiState.isImportingSheet,
            user = uiState.currentUser,
            placeCount = uiState.allPlaces.size,
            isCloudBusy = uiState.isCloudBusy,
            authMessage = uiState.authMessage,
            onSelectProfile = { profile -> viewModel.importSheet(profile.url) },
            onDeleteProfile = viewModel::deleteSheetProfile,
            onAddAndImport = viewModel::addAndSelectSheetProfile,
            onGoogleSignIn = { viewModel.signInGoogle(context) },
            onUploadCloud = viewModel::uploadToGoogleCloud,
            onRestoreCloud = viewModel::restoreFromGoogleCloud,
            onSignOut = viewModel::signOut,
          )
        }
      }
      }
    }
  }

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
        activeQuest = uiState.activeQuest,
        onCompleteQuest = viewModel::completeActiveQuest,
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

  ratingTargetPlace?.let { target ->
    RatePlaceDialog(
      place = target,
      onDismiss = { ratingTargetPlace = null },
      onSave = { stars, comment ->
        viewModel.rateVisitedPlace(target.id, target.name, stars, comment)
        ratingTargetPlace = null
      },
    )
  }

  if (showAddPlaceDialog) {
    AddPlaceManualDialog(
      isGoogleSignedIn = uiState.currentUser != null,
      onDismiss = { showAddPlaceDialog = false },
      onAdd = { name, addr, cat, review, dish, tags, syncToSheet ->
        viewModel.addPlaceManual(name, addr, cat, review, dish, tags, syncToSheet)
        showAddPlaceDialog = false
      },
    )
  }

  val alertText = localAlert ?: uiState.errorMessage
  if (alertText != null) {
    PixelDialogWindow(
      title = "THÔNG BÁO",
      headerColor = colors.coral,
      headerTextColor = Color.White,
      onDismiss = {
        localAlert = null
        viewModel.clearError()
      },
    ) {
      Text(
        text = alertText,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        color = colors.ink,
      )
      PixelButton(
        text = "ĐÓNG",
        onClick = {
          localAlert = null
          viewModel.clearError()
        },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun WheelFilterPanel(
  selectedCategory: PlaceCategory?,
  selectedTag: String?,
  availableTags: List<String>,
  maxRadiusKm: Double,
  onlyUnvisited: Boolean,
  excludedCount: Int,
  hasRealGps: Boolean,
  isLocating: Boolean,
  onSelectCategory: (PlaceCategory?) -> Unit,
  onSelectTag: (String?) -> Unit,
  onSelectRadius: (Double) -> Unit,
  onToggleUnvisited: () -> Unit,
  onResetExclusions: () -> Unit,
  onRefreshGps: () -> Unit,
) {
  val colors = LocalPixelColors.current
  PixelPanel(
    modifier = Modifier.fillMaxWidth(),
    backgroundColor = colors.cardBg,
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
          selectedColor = colors.coral.copy(alpha = 0.35f),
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
          selectedColor = Color(0xFF40916C).copy(alpha = 0.45f),
          modifier = Modifier.weight(1.05f),
        )
        listOf(2.0 to "2km", 5.0 to "5km", 10.0 to "10km", 0.0 to "Xa").forEach { (km, label) ->
          PixelChip(
            label = label,
            selected = maxRadiusKm == km,
            onClick = { onSelectRadius(km) },
            selectedColor = colors.teal.copy(alpha = 0.35f),
            modifier = Modifier.weight(1f),
          )
        }
      }

      if (availableTags.isNotEmpty() || excludedCount > 0) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          if (excludedCount > 0) {
            PixelChip(
              label = "Đã ẩn $excludedCount ✕",
              selected = true,
              selectedColor = colors.coral.copy(alpha = 0.35f),
              onClick = onResetExclusions,
            )
          }
          availableTags.forEach { tag ->
            PixelChip(
              label = "#$tag",
              selected = selectedTag == tag,
              selectedColor = colors.gold.copy(alpha = 0.5f),
              onClick = { onSelectTag(if (selectedTag == tag) null else tag) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LuckyWheelWithCenterButton(
  candidates: List<WheelCandidate>,
  rotationProvider: () -> Float,
  isSpinning: Boolean,
  onSpinClick: () -> Unit,
) {
  val colors = LocalPixelColors.current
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

  val pulseTransition = rememberInfiniteTransition(label = "quayPulse")
  val pulseScale by pulseTransition.animateFloat(
    initialValue = 1f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 750),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "quayScale",
  )

  Box(
    modifier = Modifier.size(310.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer { rotationZ = rotationProvider() },
    ) {
      val deg = rotationProvider()
      val ledPhase = ((deg / 18f).toInt()) % 2
      val diameter = size.minDimension - 22f
      val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
      val arcSize = Size(diameter, diameter)
      val radius = diameter / 2f
      val center = Offset(size.width / 2f, size.height / 2f)

      drawCircle(color = colors.border, radius = radius + 11f, center = center)
      drawCircle(color = colors.gold, radius = radius + 7f, center = center)
      drawCircle(color = colors.border, radius = radius + 2f, center = center)

      val rimRadius = radius + 4.5f
      for (i in 0 until 16) {
        val angleRad = Math.toRadians(i * 22.5)
        val rx = center.x + (rimRadius * cos(angleRad)).toFloat()
        val ry = center.y + (rimRadius * sin(angleRad)).toFloat()
        val lit = (i + ledPhase) % 2 == 0
        drawCircle(
          color = if (lit) Color.White else colors.coral,
          radius = if (isSpinning && lit) 4.0f else 3.2f,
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
            color = colors.border,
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

    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          rotationZ = if (isSpinning && candidates.isNotEmpty()) {
            val slice = 360f / candidates.size
            val mod = ((rotationProvider() % slice) + slice) % slice
            if (mod < slice * 0.25f) -10f else 0f
          } else {
            0f
          }
        },
    ) {
      val cx = size.width / 2f
      val pointer = Path().apply {
        moveTo(cx, 28f)
        lineTo(cx - 16f, 2f)
        lineTo(cx + 16f, 2f)
        close()
      }
      drawPath(pointer, color = colors.coral)
      drawPath(pointer, color = colors.border, style = Stroke(width = 4f))
    }

    Box(
      modifier = Modifier
        .size(84.dp)
        .graphicsLayer {
          val s = if (canSpin) pulseScale else 1f
          scaleX = s
          scaleY = s
        }
        .clip(CircleShape)
        .background(if (canSpin) colors.gold else Color(0xFFDAD5C9))
        .border(3.dp, colors.border, CircleShape)
        .clickable(enabled = canSpin, onClick = onSpinClick),
      contentAlignment = Alignment.Center,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = if (isSpinning) "..." else "QUAY",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 16.sp,
          color = Color(0xFF232230),
        )
        Text(
          text = "${candidates.size}",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          fontSize = 10.sp,
          color = Color(0xFF232230),
        )
      }
    }
  }
}

@Composable
private fun EatOrSkipPopup(
  candidate: WheelCandidate,
  activeQuest: String?,
  onCompleteQuest: () -> Unit,
  onSkip: () -> Unit,
  onEat: () -> Unit,
  onShare: () -> Unit,
  onOpenUrl: (String) -> Unit,
) {
  val colors = LocalPixelColors.current
  val kindLabel = if (candidate.place.category == PlaceCategory.HANGOUT) "Quán nước" else "Quán ăn"
  val distanceLabel = if (candidate.distanceKm >= 0.0) {
    String.format(java.util.Locale.US, " • %.2f km", candidate.distanceKm)
  } else {
    ""
  }

  val popScale = remember { Animatable(0.72f) }
  val burstProgress = remember { Animatable(0f) }
  LaunchedEffect(candidate.place.id) {
    popScale.snapTo(0.72f)
    burstProgress.snapTo(0f)
    launch {
      popScale.animateTo(
        targetValue = 1f,
        animationSpec = spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMediumLow,
        ),
      )
    }
    launch {
      burstProgress.animateTo(1f, animationSpec = tween(durationMillis = 700))
    }
  }

  val burstParticles = remember(candidate.place.id) {
    List(18) { idx ->
      val angle = (idx * 20.0) * Math.PI / 180.0
      Triple(cos(angle).toFloat(), sin(angle).toFloat(), WheelSliceColors[idx % WheelSliceColors.size])
    }
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer {
        scaleX = popScale.value
        scaleY = popScale.value
      },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val t = burstProgress.value
      if (t < 0.98f) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val dist = t * (size.minDimension * 0.65f)
        val alpha = (1f - t).coerceIn(0f, 1f)
        burstParticles.forEach { (dx, dy, col) ->
          drawRect(
            color = col.copy(alpha = alpha),
            topLeft = Offset(cx + dx * dist - 5f, cy + dy * dist - 5f),
            size = Size(10f, 10f),
          )
        }
      }
    }

    PixelPanel(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.cardBg,
      contentPadding = PaddingValues(16.dp),
    ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(colors.gold, PixelShape)
          .border(2.dp, colors.border, PixelShape)
          .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "★ CHỐT QUÁN NÀY NHÉ! ★",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 11.sp,
          color = Color(0xFF232230),
        )
      }
      Text(
        text = "$kindLabel$distanceLabel",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = colors.teal,
      )
      Text(
        text = candidate.place.name,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp,
        color = colors.ink,
      )
      Text(
        text = "Địa chỉ: ${candidate.place.address}",
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        color = colors.ink,
      )
      candidate.place.notes?.let { notes ->
        Text(
          text = notes,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = colors.muted,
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
            selectedColor = colors.gold.copy(alpha = 0.65f),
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
          color = colors.blue,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.clickable { onOpenUrl(httpUrl) },
        )
      }

      activeQuest?.let { quest ->
        PixelPanel(
          modifier = Modifier.fillMaxWidth(),
          backgroundColor = colors.surface,
          shadowOffset = 2.dp,
          contentPadding = PaddingValues(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "MINI QUEST (+20 XP)",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.sp,
                color = colors.gold,
              )
              Text(
                text = quest,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = colors.ink,
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            PixelChip(
              label = "Xong!",
              selected = true,
              selectedColor = colors.teal.copy(alpha = 0.4f),
              onClick = onCompleteQuest,
            )
          }
        }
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
          containerColor = colors.surface,
          contentColor = colors.ink,
        )
        PixelButton(
          text = "ĂN (CHỈ ĐƯỜNG)",
          onClick = onEat,
          modifier = Modifier.weight(1f),
          containerColor = colors.teal,
          contentColor = Color.White,
        )
      }
    }
  }
  }
}

@Composable
private fun ReactionOverlay(type: ReactionType) {
  val colors = LocalPixelColors.current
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
          val particleColor = if (type == ReactionType.CELEBRATE) color else colors.blue
          val sz = if (type == ReactionType.CELEBRATE) 14f else 10f
          drawRect(
            color = particleColor,
            topLeft = Offset(x, y),
            size = Size(sz, if (type == ReactionType.CELEBRATE) sz else sz * 1.8f),
          )
        }
      }

      PixelPanel(
        backgroundColor = if (type == ReactionType.CELEBRATE) colors.gold else colors.cardBg,
        contentPadding = PaddingValues(18.dp),
      ) {
        val textInk = if (type == ReactionType.CELEBRATE) Color(0xFF232230) else colors.ink
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = if (type == ReactionType.CELEBRATE) "CHÚC MỪNG!" else "TIẾC QUÁ...",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 20.sp,
            color = textInk,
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
            color = textInk,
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
  isBanned: Boolean,
  onToggleBan: () -> Unit,
  onToggleVisited: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = LocalPixelColors.current
  val kind = if (place.category == PlaceCategory.HANGOUT) "Quán nước" else "Quán ăn"
  PixelPanel(
    modifier = Modifier.fillMaxWidth(),
    backgroundColor = colors.surface,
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
          color = colors.ink,
        )
        Text(
          text = place.address,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = colors.muted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        place.notes?.let { notes ->
          Text(
            text = notes,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = colors.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(modifier = Modifier.width(6.dp))
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PixelChip(
          label = if (isVisited) "Đã đến ✓" else "Chưa đi",
          selected = isVisited,
          selectedColor = Color(0xFF40916C).copy(alpha = 0.45f),
          onClick = onToggleVisited,
        )
        PixelChip(
          label = if (isBanned) "Đã ẩn ✕" else "Ẩn hôm nay",
          selected = isBanned,
          selectedColor = colors.coral.copy(alpha = 0.35f),
          onClick = onToggleBan,
        )
        TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
          Text(
            text = "XÓA",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = colors.coral,
          )
        }
      }
    }
  }
}

@Composable
private fun RatePlaceDialog(
  place: Place,
  onDismiss: () -> Unit,
  onSave: (Int, String) -> Unit,
) {
  val colors = LocalPixelColors.current
  var stars by remember { mutableIntStateOf(5) }
  var comment by remember { mutableStateOf("") }

  PixelDialogWindow(
    title = "ĐÁNH GIÁ QUÁN",
    headerColor = colors.gold,
    onDismiss = onDismiss,
  ) {
    Text(
      text = place.name,
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 14.sp,
      color = colors.ink,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      (1..5).forEach { value ->
        PixelChip(
          label = "${value}★",
          selected = value <= stars,
          onClick = { stars = value },
          modifier = Modifier.weight(1f),
        )
      }
    }
    OutlinedTextField(
      value = comment,
      onValueChange = { comment = it },
      label = { Text("Nhận xét ngắn (tùy chọn)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PixelButton(
        text = "HỦY",
        onClick = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.ink,
        modifier = Modifier.weight(1f),
      )
      PixelButton(
        text = "LƯU (+15 XP)",
        onClick = { onSave(stars, comment) },
        containerColor = colors.teal,
        contentColor = Color.White,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun AddPlaceManualDialog(
  isGoogleSignedIn: Boolean,
  onDismiss: () -> Unit,
  onAdd: (String, String, PlaceCategory, String?, String?, List<String>, Boolean) -> Unit,
) {
  val colors = LocalPixelColors.current
  var name by remember { mutableStateOf("") }
  var address by remember { mutableStateOf("") }
  var dish by remember { mutableStateOf("") }
  var reviewUrl by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(PlaceCategory.FOOD) }
  var selectedTags by remember { mutableStateOf(setOf<String>()) }
  var syncToSheet by remember { mutableStateOf(false) }

  val presetTags = listOf("Đi chơi", "Trong nhà", "Ngoài trời", "Nhóm bạn", "Hẹn hò", "Tối/Đêm")

  PixelDialogWindow(
    title = "THÊM ĐỊA ĐIỂM / HOẠT ĐỘNG",
    headerColor = colors.teal,
    headerTextColor = Color.White,
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Tên quán / hoạt động *") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Địa chỉ *") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PixelChip(
          label = "Quán ăn",
          selected = category == PlaceCategory.FOOD,
          onClick = { category = PlaceCategory.FOOD },
          modifier = Modifier.weight(1f),
        )
        PixelChip(
          label = "Nước / Đi chơi",
          selected = category == PlaceCategory.HANGOUT,
          onClick = { category = PlaceCategory.HANGOUT },
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        presetTags.forEach { tag ->
          val active = tag in selectedTags
          PixelChip(
            label = "#$tag",
            selected = active,
            onClick = {
              selectedTags = if (active) selectedTags - tag else selectedTags + tag
            },
          )
        }
      }
      OutlinedTextField(
        value = dish,
        onValueChange = { dish = it },
        label = { Text("Món / hoạt động / ghi chú (tùy chọn)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = reviewUrl,
        onValueChange = { reviewUrl = it },
        label = { Text("Link review TikTok/FB (tùy chọn)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      PixelChip(
        label = if (syncToSheet) "Ghi vào Google Sheet ✓" else "Ghi thêm vào Google Sheet",
        selected = syncToSheet,
        onClick = {
          if (isGoogleSignedIn) {
            syncToSheet = !syncToSheet
          }
        },
        selectedColor = PixelPalette.Teal.copy(alpha = 0.35f),
      )
      if (!isGoogleSignedIn) {
        Text(
          text = "(Đăng nhập Google trong ☰ để bật ghi ngược vào Sheet)",
          fontFamily = FontFamily.Monospace,
          fontSize = 10.sp,
          color = colors.muted,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PixelButton(
          text = "HỦY",
          onClick = onDismiss,
          containerColor = colors.surface,
          contentColor = colors.ink,
          modifier = Modifier.weight(1f),
        )
        PixelButton(
          text = "LƯU",
          enabled = name.isNotBlank() && address.isNotBlank(),
          onClick = {
            onAdd(name, address, category, reviewUrl, dish, selectedTags.toList(), syncToSheet)
          },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun ImportSheetDialog(
  currentUrl: String,
  profiles: List<SheetProfile>,
  onSelectProfile: (SheetProfile) -> Unit,
  onDeleteProfile: (String) -> Unit,
  onDismiss: () -> Unit,
  onAddAndImport: (String, String) -> Unit,
) {
  val colors = LocalPixelColors.current
  var sheetName by remember { mutableStateOf("") }
  var sheetUrl by remember(currentUrl) { mutableStateOf(currentUrl) }

  PixelDialogWindow(
    title = "QUẢN LÝ BỘ GOOGLE SHEET",
    headerColor = colors.gold,
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Chọn nhanh bộ Sheet đã lưu:",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = colors.ink,
      )
      profiles.forEach { profile ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PixelChip(
            label = profile.name,
            selected = profile.url == currentUrl,
            onClick = { onSelectProfile(profile) },
            modifier = Modifier.weight(1f),
          )
          if (profiles.size > 1) {
            PixelChip(
              label = "Xóa",
              selected = false,
              onClick = { onDeleteProfile(profile.id) },
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = "Hoặc thêm bộ Sheet mới:",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = colors.ink,
      )
      OutlinedTextField(
        value = sheetName,
        onValueChange = { sheetName = it },
        label = { Text("Tên gợi nhớ (vd: Nha Trang, Cafe)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = sheetUrl,
        onValueChange = { sheetUrl = it },
        label = { Text("Link Google Sheet") },
        maxLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PixelButton(
          text = "ĐÓNG",
          onClick = onDismiss,
          containerColor = colors.surface,
          contentColor = colors.ink,
          modifier = Modifier.weight(1f),
        )
        PixelButton(
          text = "LƯU & TẢI",
          enabled = sheetUrl.isNotBlank(),
          onClick = { onAddAndImport(sheetName, sheetUrl) },
          containerColor = colors.teal,
          contentColor = Color.White,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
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
  val colors = LocalPixelColors.current
  PixelDialogWindow(
    title = "TÀI KHOẢN & CLOUD",
    headerColor = colors.blue,
    headerTextColor = Color.White,
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (user == null) {
        Text(
          text = "Đăng nhập Google để tải dữ liệu ($placeCount quán) lên Google Drive Cloud của bạn.",
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = colors.ink,
        )
        PixelButton(
          text = "ĐĂNG NHẬP GOOGLE",
          onClick = onGoogleSignIn,
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        Text(
          text = "Tài khoản: ${user.displayName}",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.sp,
          color = colors.ink,
        )
        user.email?.let {
          Text(
            text = it,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = colors.muted,
          )
        }
        PixelButton(
          text = if (isCloudBusy) "ĐANG XỬ LÝ..." else "TẢI LÊN CLOUD ($placeCount)",
          onClick = onUploadCloud,
          enabled = !isCloudBusy,
          containerColor = colors.teal,
          contentColor = Color.White,
          modifier = Modifier.fillMaxWidth(),
        )
        PixelButton(
          text = "KHÔI PHỤC TỪ CLOUD",
          onClick = onRestoreCloud,
          enabled = !isCloudBusy,
          containerColor = colors.surface,
          contentColor = colors.ink,
          modifier = Modifier.fillMaxWidth(),
        )
        PixelButton(
          text = "ĐĂNG XUẤT",
          onClick = onSignOut,
          containerColor = colors.coral,
          contentColor = Color.White,
          modifier = Modifier.fillMaxWidth(),
        )
      }
      authMessage?.let { msg ->
        Text(
          text = msg,
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = colors.teal,
        )
      }
    }
  }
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

@Composable
private fun ComboTourDialog(
  stops: List<ComboStop>,
  onSpinCombo: () -> Unit,
  onRerollStep: (Int) -> Unit,
  onOpenMaps: (Place) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = LocalPixelColors.current
  val context = LocalContext.current

  PixelDialogWindow(
    title = "COMBO LỊCH TRÌNH 3 MÓN",
    headerColor = colors.purple,
    headerTextColor = Color.White,
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Gợi ý chuỗi Ăn → Uống → Đi chơi gần nhau (<3 km):",
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        color = colors.muted,
      )
      if (stops.isEmpty()) {
        Text(
          text = "Bấm Quay Combo để tạo lịch trình!",
          fontFamily = FontFamily.Monospace,
          fontSize = 12.sp,
          color = colors.ink,
        )
      } else {
        stops.forEachIndexed { idx, stop ->
          PixelPanel(
            modifier = Modifier.fillMaxWidth(),
            backgroundColor = colors.surface,
            shadowOffset = 2.dp,
            contentPadding = PaddingValues(10.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = stop.stepLabel,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                color = colors.teal,
              )
              Text(
                text = stop.candidate.place.name,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = colors.ink,
              )
              Text(
                text = stop.candidate.place.address,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PixelChip(
                  label = "Đổi bước này",
                  selected = false,
                  onClick = { onRerollStep(idx) },
                )
                PixelChip(
                  label = "Chỉ đường ↗",
                  selected = true,
                  selectedColor = colors.teal.copy(alpha = 0.35f),
                  onClick = { onOpenMaps(stop.candidate.place) },
                )
              }
            }
          }
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (stops.isNotEmpty()) {
          PixelButton(
            text = "CHIA SẺ ↗",
            onClick = { shareComboTour(context, stops) },
            containerColor = colors.blue,
            contentColor = Color.White,
            modifier = Modifier.weight(1f),
          )
        }
        PixelButton(
          text = "QUAY LẠI COMBO",
          onClick = onSpinCombo,
          modifier = Modifier.weight(1.2f),
        )
      }
    }
  }
}

@Composable
private fun PassportDialog(
  allPlaces: List<Place>,
  questXp: Int,
  questsDone: Int,
  comboCount: Int,
  onOpenMaps: (Place) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = LocalPixelColors.current
  val visited = allPlaces.filter { it.notes.orEmpty().contains("Đã đến", ignoreCase = true) }
  val fiveStars = visited.filter { it.notes.orEmpty().contains("5/5★") }
  val level = 1 + questXp / 100
  val rankTitle = when {
    level >= 5 -> "Huyền thoại ẩm thực"
    level >= 3 -> "Thổ địa sành sỏi"
    level >= 2 -> "Nhà thám hiểm"
    else -> "Tân binh Pixel"
  }
  val badges = buildList {
    if (visited.isNotEmpty()) add("🏅 Khởi hành (${visited.size} nơi)")
    if (fiveStars.isNotEmpty()) add("⭐ Gu sành ăn (${fiveStars.size} quán 5★)")
    if (questsDone >= 3) add("🎲 Thợ săn Quest ($questsDone)")
    if (comboCount >= 1) add("🗺️ Bậc thầy Combo ($comboCount)")
  }

  PixelDialogWindow(
    title = "HỘ CHIẾU PIXEL • Lv.$level",
    headerColor = colors.gold,
    onDismiss = onDismiss,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PixelPanel(
        modifier = Modifier.fillMaxWidth(),
        backgroundColor = colors.surface,
        shadowOffset = 2.dp,
        contentPadding = PaddingValues(10.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Danh hiệu: $rankTitle",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = colors.gold,
          )
          PixelProgressBar(
            progress = (questXp % 100) / 100f,
            fillColor = colors.teal,
          )
          Text(
            text = "XP: $questXp (${questXp % 100}/100 lên cấp) • Quest xong: $questsDone",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = colors.ink,
          )
          Text(
            text = "Đã khám phá: ${visited.size}/${allPlaces.size} địa điểm",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = colors.muted,
          )
        }
      }

      if (badges.isNotEmpty()) {
        Text(
          text = "Huy hiệu đã mở khóa:",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          fontSize = 11.sp,
          color = colors.ink,
        )
        badges.forEach { b ->
          Text(
            text = b,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = colors.teal,
          )
        }
      }

      Text(
        text = "Nhật ký đã đến (${visited.size}):",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = colors.ink,
      )
      if (visited.isEmpty()) {
        Text(
          text = "Chưa có địa điểm nào được xác nhận \"Đã đến\".",
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = colors.muted,
        )
      } else {
        visited.take(15).forEach { place ->
          PixelPanel(
            modifier = Modifier.fillMaxWidth(),
            backgroundColor = colors.surface,
            shadowOffset = 1.dp,
            contentPadding = PaddingValues(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = place.name,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                  fontSize = 11.sp,
                  color = colors.ink,
                )
                place.notes?.let { n ->
                  Text(
                    text = n,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = colors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              PixelChip(
                label = "Đi lại",
                selected = false,
                onClick = { onOpenMaps(place) },
              )
            }
          }
        }
      }
      PixelButton(
        text = "ĐÓNG",
        onClick = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.ink,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

private fun shareComboTour(context: Context, stops: List<ComboStop>) {
  val lines = stops.joinToString("\n") { stop ->
    "${stop.stepLabel}: ${stop.candidate.place.name} (${stop.candidate.place.address})"
  }
  val text = "Lịch trình J1IT hôm nay:\n$lines"
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_TEXT, text)
  }
  runCatching {
    context.startActivity(Intent.createChooser(intent, "Chia sẻ Combo lịch trình"))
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

@Composable
private fun PixelBottomNavBar(
  activeTab: BottomNavTab,
  placeCount: Int,
  level: Int,
  onSelectTab: (BottomNavTab) -> Unit,
) {
  val colors = LocalPixelColors.current
  val haptic = LocalHapticFeedback.current
  val items = listOf(
    Triple(BottomNavTab.COMBO, "🗺️", "Combo"),
    Triple(BottomNavTab.PLACES, "📋", "Quán($placeCount)"),
    Triple(BottomNavTab.WHEEL, "🎡", "Bánh xe"),
    Triple(BottomNavTab.PASSPORT, "🏅", "Lv.$level"),
    Triple(BottomNavTab.SHEET_CLOUD, "☁️", "Sheet"),
  )

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(colors.cardBg)
      .border(2.dp, colors.border)
      .padding(horizontal = 6.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items.forEach { (tab, icon, label) ->
      val isCenter = tab == BottomNavTab.WHEEL
      val selected = activeTab == tab
      val interactionSource = remember { MutableInteractionSource() }
      val isPressed by interactionSource.collectIsPressedAsState()
      val pressScale by animateFloatAsState(
        targetValue = when {
          isPressed -> 0.90f
          selected -> 1.03f
          else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "navTabScale",
      )
      val bg = when {
        isCenter && selected -> colors.gold
        isCenter -> colors.gold.copy(alpha = 0.65f)
        selected -> colors.teal.copy(alpha = 0.35f)
        else -> colors.surface
      }
      val fg = if (isCenter) Color(0xFF232230) else colors.ink

      Box(
        modifier = Modifier
          .weight(if (isCenter) 1.25f else 1f)
          .height(if (isCenter) 52.dp else 46.dp)
          .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
          }
          .drawBehind {
            val offset = if (selected) 2.dp.toPx() else 1.5.dp.toPx()
            drawRect(color = colors.border, topLeft = Offset(offset, offset), size = size)
          }
          .background(bg, PixelShape)
          .border(if (selected) 2.dp else 1.5.dp, colors.border, PixelShape)
          .clickable(
            interactionSource = interactionSource,
            indication = null,
          ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelectTab(tab)
          }
          .padding(horizontal = 2.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            text = icon,
            fontSize = if (isCenter) 17.sp else 14.sp,
          )
          Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected || isCenter) FontWeight.ExtraBold else FontWeight.SemiBold,
            fontSize = if (isCenter) 10.sp else 9.sp,
            color = fg,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}

@Composable
private fun ComboTabView(
  stops: List<ComboStop>,
  onSpinCombo: () -> Unit,
  onRerollStep: (Int) -> Unit,
  onOpenMaps: (Place) -> Unit,
  onShareCombo: () -> Unit,
) {
  val colors = LocalPixelColors.current
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    PixelPanel(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.purple,
      shadowOffset = 3.dp,
      contentPadding = PaddingValues(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "COMBO LỊCH TRÌNH 3 MÓN",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 14.sp,
          color = Color.White,
        )
        Text(
          text = "Chuỗi Ăn → Uống → Đi chơi gần nhau (<3 km)",
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = Color.White.copy(alpha = 0.9f),
        )
      }
    }

    if (stops.isEmpty()) {
      PixelPanel(modifier = Modifier.fillMaxWidth(), backgroundColor = colors.cardBg) {
        Text(
          text = "Bấm QUAY LẠI COMBO để tạo lịch trình ngẫu nhiên!",
          fontFamily = FontFamily.Monospace,
          fontSize = 12.sp,
          color = colors.ink,
        )
      }
    } else {
      stops.forEachIndexed { idx, stop ->
        PixelPanel(
          modifier = Modifier.fillMaxWidth(),
          backgroundColor = colors.surface,
          shadowOffset = 2.dp,
          contentPadding = PaddingValues(10.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
              text = stop.stepLabel,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.ExtraBold,
              fontSize = 11.sp,
              color = colors.teal,
            )
            Text(
              text = stop.candidate.place.name,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
              fontSize = 14.sp,
              color = colors.ink,
            )
            Text(
              text = stop.candidate.place.address,
              fontFamily = FontFamily.Monospace,
              fontSize = 11.sp,
              color = colors.muted,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              PixelChip(
                label = "Đổi bước này",
                selected = false,
                onClick = { onRerollStep(idx) },
              )
              PixelChip(
                label = "Chỉ đường ↗",
                selected = true,
                selectedColor = colors.teal.copy(alpha = 0.35f),
                onClick = { onOpenMaps(stop.candidate.place) },
              )
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (stops.isNotEmpty()) {
        PixelButton(
          text = "CHIA SẺ ↗",
          onClick = onShareCombo,
          containerColor = colors.blue,
          contentColor = Color.White,
          modifier = Modifier.weight(1f),
        )
      }
      PixelButton(
        text = "QUAY LẠI COMBO",
        onClick = onSpinCombo,
        modifier = Modifier.weight(1.2f),
      )
    }
  }
}

@Composable
private fun PlacesTabView(
  allPlaces: List<Place>,
  excludedIds: List<String>,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  categoryFilter: PlaceCategory?,
  onCategoryFilterChange: (PlaceCategory?) -> Unit,
  onToggleBan: (String) -> Unit,
  onToggleVisited: (Place, Boolean) -> Unit,
  onDelete: (String) -> Unit,
  onAddPlace: () -> Unit,
) {
  val colors = LocalPixelColors.current
  val query = searchQuery.trim().lowercase()
  val shownPlaces = allPlaces
    .filter { categoryFilter == null || it.category == categoryFilter }
    .filter {
      query.isEmpty() ||
        it.name.lowercase().contains(query) ||
        it.address.lowercase().contains(query) ||
        it.notes.orEmpty().lowercase().contains(query)
    }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "DANH SÁCH (${shownPlaces.size}/${allPlaces.size})",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 15.sp,
        color = colors.ink,
      )
      PixelChip(
        label = "+ Thêm mới",
        selected = true,
        selectedColor = colors.gold,
        onClick = onAddPlace,
      )
    }
    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchChange,
      label = { Text("Tìm tên quán, hoạt động, địa chỉ...") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      PixelChip(
        label = "Tất cả",
        selected = categoryFilter == null,
        onClick = { onCategoryFilterChange(null) },
      )
      PixelChip(
        label = "Quán ăn",
        selected = categoryFilter == PlaceCategory.FOOD,
        onClick = { onCategoryFilterChange(PlaceCategory.FOOD) },
      )
      PixelChip(
        label = "Nước / Chơi",
        selected = categoryFilter == PlaceCategory.HANGOUT,
        onClick = { onCategoryFilterChange(PlaceCategory.HANGOUT) },
      )
    }
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(shownPlaces, key = { it.id }) { place ->
        val isVisited = place.notes.orEmpty().contains("Đã đến", ignoreCase = true)
        val isBanned = place.id in excludedIds
        SavedPlaceRow(
          place = place,
          isVisited = isVisited,
          isBanned = isBanned,
          onToggleBan = { onToggleBan(place.id) },
          onToggleVisited = { onToggleVisited(place, isVisited) },
          onDelete = { onDelete(place.id) },
        )
      }
    }
  }
}

@Composable
private fun PassportTabView(
  allPlaces: List<Place>,
  questXp: Int,
  questsDone: Int,
  comboCount: Int,
  onOpenMaps: (Place) -> Unit,
) {
  val colors = LocalPixelColors.current
  val visited = allPlaces.filter { it.notes.orEmpty().contains("Đã đến", ignoreCase = true) }
  val fiveStars = visited.filter { it.notes.orEmpty().contains("5/5★") }
  val level = 1 + questXp / 100
  val rankTitle = when {
    level >= 5 -> "Huyền thoại ẩm thực"
    level >= 3 -> "Thổ địa sành sỏi"
    level >= 2 -> "Nhà thám hiểm"
    else -> "Tân binh Pixel"
  }
  val badges = buildList {
    if (visited.isNotEmpty()) add("🏅 Khởi hành (${visited.size} nơi)")
    if (fiveStars.isNotEmpty()) add("⭐ Gu sành ăn (${fiveStars.size} quán 5★)")
    if (questsDone >= 3) add("🎲 Thợ săn Quest ($questsDone)")
    if (comboCount >= 1) add("🗺️ Bậc thầy Combo ($comboCount)")
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    PixelPanel(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.gold,
      shadowOffset = 3.dp,
      contentPadding = PaddingValues(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "HỘ CHIẾU PIXEL • Lv.$level",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 15.sp,
          color = Color(0xFF232230),
        )
        Text(
          text = "Danh hiệu: $rankTitle",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.Bold,
          fontSize = 12.sp,
          color = Color(0xFF232230),
        )
      }
    }

    PixelPanel(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.surface,
      shadowOffset = 2.dp,
      contentPadding = PaddingValues(10.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PixelProgressBar(
          progress = (questXp % 100) / 100f,
          fillColor = colors.teal,
        )
        Text(
          text = "XP: $questXp (${questXp % 100}/100 lên cấp) • Quest xong: $questsDone",
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = colors.ink,
        )
        Text(
          text = "Đã khám phá: ${visited.size}/${allPlaces.size} địa điểm",
          fontFamily = FontFamily.Monospace,
          fontSize = 11.sp,
          color = colors.muted,
        )
      }
    }

    if (badges.isNotEmpty()) {
      PixelPanel(
        modifier = Modifier.fillMaxWidth(),
        backgroundColor = colors.cardBg,
        shadowOffset = 2.dp,
        contentPadding = PaddingValues(10.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "HUY HIỆU ĐÃ MỞ KHÓA:",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp,
            color = colors.ink,
          )
          badges.forEach { b ->
            Text(
              text = b,
              fontFamily = FontFamily.Monospace,
              fontSize = 11.sp,
              color = colors.teal,
            )
          }
        }
      }
    }

    Text(
      text = "NHẬT KÝ ĐÃ ĐẾN (${visited.size}):",
      fontFamily = FontFamily.Monospace,
      fontWeight = FontWeight.ExtraBold,
      fontSize = 12.sp,
      color = colors.ink,
    )
    if (visited.isEmpty()) {
      Text(
        text = "Chưa có địa điểm nào được xác nhận \"Đã đến\".",
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        color = colors.muted,
      )
    } else {
      visited.forEach { place ->
        PixelPanel(
          modifier = Modifier.fillMaxWidth(),
          backgroundColor = colors.surface,
          shadowOffset = 1.dp,
          contentPadding = PaddingValues(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = place.name,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = colors.ink,
              )
              place.notes?.let { n ->
                Text(
                  text = n,
                  fontFamily = FontFamily.Monospace,
                  fontSize = 10.sp,
                  color = colors.muted,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            PixelChip(
              label = "Đi lại",
              selected = false,
              onClick = { onOpenMaps(place) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SheetCloudTabView(
  currentUrl: String,
  profiles: List<SheetProfile>,
  isImportingSheet: Boolean,
  user: SignedInUser?,
  placeCount: Int,
  isCloudBusy: Boolean,
  authMessage: String?,
  onSelectProfile: (SheetProfile) -> Unit,
  onDeleteProfile: (String) -> Unit,
  onAddAndImport: (String, String) -> Unit,
  onGoogleSignIn: () -> Unit,
  onUploadCloud: () -> Unit,
  onRestoreCloud: () -> Unit,
  onSignOut: () -> Unit,
) {
  val colors = LocalPixelColors.current
  var sheetName by remember { mutableStateOf("") }
  var sheetUrl by remember(currentUrl) { mutableStateOf(currentUrl) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    PixelPanel(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.cardBg,
      shadowOffset = 2.dp,
      contentPadding = PaddingValues(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "BỘ GOOGLE SHEET (${profiles.size})",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.sp,
          color = colors.ink,
        )
        profiles.forEach { profile ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            PixelChip(
              label = profile.name,
              selected = profile.url == currentUrl,
              onClick = { onSelectProfile(profile) },
              modifier = Modifier.weight(1f),
            )
            if (profiles.size > 1) {
              PixelChip(
                label = "Xóa",
                selected = false,
                onClick = { onDeleteProfile(profile.id) },
              )
            }
          }
        }
        OutlinedTextField(
          value = sheetName,
          onValueChange = { sheetName = it },
          label = { Text("Tên gợi nhớ (vd: Nha Trang, Cafe)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = sheetUrl,
          onValueChange = { sheetUrl = it },
          label = { Text("Link Google Sheet") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        PixelButton(
          text = if (isImportingSheet) "ĐANG TẢI SHEET..." else "LƯU & NẠP SHEET",
          enabled = sheetUrl.isNotBlank() && !isImportingSheet,
          onClick = { onAddAndImport(sheetName, sheetUrl) },
          containerColor = colors.teal,
          contentColor = Color.White,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    PixelPanel(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.surface,
      shadowOffset = 2.dp,
      contentPadding = PaddingValues(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "GOOGLE ACCOUNT & CLOUD BACKUP",
          fontFamily = FontFamily.Monospace,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 13.sp,
          color = colors.blue,
        )
        if (user == null) {
          Text(
            text = "Đăng nhập Google để sao lưu $placeCount quán lên Drive Cloud.",
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = colors.ink,
          )
          PixelButton(
            text = "ĐĂNG NHẬP GOOGLE",
            onClick = onGoogleSignIn,
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          Text(
            text = "Tài khoản: ${user.displayName}",
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = colors.ink,
          )
          user.email?.let {
            Text(
              text = it,
              fontFamily = FontFamily.Monospace,
              fontSize = 10.sp,
              color = colors.muted,
            )
          }
          PixelButton(
            text = if (isCloudBusy) "ĐANG XỬ LÝ..." else "TẢI LÊN CLOUD ($placeCount)",
            onClick = onUploadCloud,
            enabled = !isCloudBusy,
            containerColor = colors.teal,
            contentColor = Color.White,
            modifier = Modifier.fillMaxWidth(),
          )
          PixelButton(
            text = "KHÔI PHỤC TỪ CLOUD",
            onClick = onRestoreCloud,
            enabled = !isCloudBusy,
            containerColor = colors.cardBg,
            contentColor = colors.ink,
            modifier = Modifier.fillMaxWidth(),
          )
          PixelButton(
            text = "ĐĂNG XUẤT",
            onClick = onSignOut,
            containerColor = colors.coral,
            contentColor = Color.White,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        authMessage?.let { msg ->
          Text(
            text = msg,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            color = colors.teal,
          )
        }
      }
    }
  }
}
