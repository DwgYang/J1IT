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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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

private val ModernWheelPalette = listOf(
  Color(0xFFFF5A5F), // Coral
  Color(0xFFFFB703), // Amber
  Color(0xFF10B981), // Mint
  Color(0xFF0EA5E9), // Sky
  Color(0xFF6366F1), // Indigo
  Color(0xFFF97316), // Tangerine
  Color(0xFFEC4899), // Rose
  Color(0xFF14B8A6), // Teal
)

@Composable
fun WheelScreen(
  sharedLink: String? = null,
  onSharedLinkConsumed: () -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: WheelViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val colors = if (uiState.isDarkMode) DarkJ1itColors else LightJ1itColors

  CompositionLocalProvider(LocalJ1itColors provides colors) {
    WheelScreenContent(
      uiState = uiState,
      sharedLink = sharedLink,
      onSharedLinkConsumed = onSharedLinkConsumed,
      viewModel = viewModel,
      modifier = modifier,
    )
  }
}

@Composable
private fun WheelScreenContent(
  uiState: WheelUiState,
  sharedLink: String?,
  onSharedLinkConsumed: () -> Unit,
  viewModel: WheelViewModel,
  modifier: Modifier = Modifier,
) {
  val colors = LocalJ1itColors.current
  val context = LocalContext.current
  val haptic = LocalHapticFeedback.current

  var activeTab by remember { mutableStateOf(BottomNavTab.WHEEL) }
  var showAddPlaceModal by remember { mutableStateOf(false) }
  var showSettingsMenu by remember { mutableStateOf(false) }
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
        delay(800L)
        val placeToOpen = pendingEatPlace
        pendingEatPlace = null
        activeReaction = null
        if (placeToOpen != null) {
          val err = openGoogleMapsDirections(context, placeToOpen)
          if (err != null) localAlert = err
        }
      }
      ReactionType.DISAPPOINTED -> {
        delay(600L)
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
      ModernTopBar(
        placeCount = uiState.allPlaces.size,
        showMenu = showSettingsMenu,
        isImportingSheet = uiState.isImportingSheet,
        isSpinning = uiState.isSpinning,
        soundEnabled = uiState.soundEnabled,
        isReminderEnabled = uiState.isReminderEnabled,
        isDarkMode = uiState.isDarkMode,
        onToggleMenu = { showSettingsMenu = it },
        onImportSheet = { viewModel.importSheet(uiState.sheetUrl) },
        onResetWheel = {
          viewModel.resetWheel()
          scope.launch { rotation.animateTo(0f, tween(350)) }
        },
        onToggleSound = viewModel::toggleSound,
        onToggleReminder = {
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
        onToggleDarkMode = viewModel::toggleDarkMode,
        onAddPlaceClick = { showAddPlaceModal = true },
      )
    },
    bottomBar = {
      FloatingBottomBar(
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
        .padding(innerPadding),
    ) {
      AnimatedContent(
        targetState = activeTab,
        transitionSpec = {
          fadeIn(tween(180)) togetherWith fadeOut(tween(140))
        },
        label = "modernTabTransition",
      ) { tab ->
        when (tab) {
          BottomNavTab.WHEEL -> {
            Column(
              modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              AnimatedVisibility(
                visible = uiState.lastNavigatedPlace != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
              ) {
                uiState.lastNavigatedPlace?.let { navPlace ->
                  BentoCard(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 16.dp),
                    backgroundColor = colors.surface,
                    contentPadding = PaddingValues(14.dp),
                  ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      Text(
                        text = "Bạn vừa chỉ đường tới \"${navPlace.name}\". Đã đến trải nghiệm chưa?",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.ink,
                      )
                      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BentoChip(
                          label = "Đã đến & Đánh giá ★",
                          selected = true,
                          selectedColor = colors.mint,
                          selectedTextColor = Color.White,
                          onClick = { ratingTargetPlace = navPlace },
                        )
                        BentoChip(
                          label = "Chưa / Đổi ý",
                          selected = false,
                          onClick = viewModel::dismissLastNavigated,
                        )
                      }
                    }
                  }
                }
              }

              CompactFilterStrip(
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
                  BentoCard(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 16.dp),
                    backgroundColor = colors.surfaceElevated,
                    elevation = 1.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                  ) {
                    Text(
                      text = msg,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Medium,
                      color = colors.ink,
                    )
                  }
                }
              }

              Spacer(modifier = Modifier.height(4.dp))

              ModernLuckyWheel(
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
                BentoCard(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text(
                      text = if (uiState.allPlaces.isEmpty()) {
                        "Chưa có địa điểm nào. Hãy mở tab Cloud bên dưới để nạp Google Sheet."
                      } else {
                        "Không có địa điểm nào khớp bộ lọc hiện tại."
                      },
                      fontSize = 13.sp,
                      color = colors.muted,
                    )
                    if (uiState.excludedIds.isNotEmpty()) {
                      BentoButton(
                        text = "Bỏ ẩn tất cả (${uiState.excludedIds.size})",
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
              onAddPlace = { showAddPlaceModal = true },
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
      WinnerPopupCard(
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
    RatePlaceModal(
      place = target,
      onDismiss = { ratingTargetPlace = null },
      onSave = { stars, comment ->
        viewModel.rateVisitedPlace(target.id, target.name, stars, comment)
        ratingTargetPlace = null
      },
    )
  }

  if (showAddPlaceModal) {
    AddPlaceModal(
      isGoogleSignedIn = uiState.currentUser != null,
      onDismiss = { showAddPlaceModal = false },
      onAdd = { name, addr, cat, review, dish, tags, syncToSheet ->
        viewModel.addPlaceManual(name, addr, cat, review, dish, tags, syncToSheet)
        showAddPlaceModal = false
      },
    )
  }

  val alertText = localAlert ?: uiState.errorMessage
  if (alertText != null) {
    BentoModal(
      title = "Thông báo",
      accentColor = colors.danger,
      onDismiss = {
        localAlert = null
        viewModel.clearError()
      },
    ) {
      Text(text = alertText, fontSize = 13.sp, color = colors.ink)
      BentoButton(
        text = "Đóng",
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
private fun ModernTopBar(
  placeCount: Int,
  showMenu: Boolean,
  isImportingSheet: Boolean,
  isSpinning: Boolean,
  soundEnabled: Boolean,
  isReminderEnabled: Boolean,
  isDarkMode: Boolean,
  onToggleMenu: (Boolean) -> Unit,
  onImportSheet: () -> Unit,
  onResetWheel: () -> Unit,
  onToggleSound: () -> Unit,
  onToggleReminder: () -> Unit,
  onToggleDarkMode: () -> Unit,
  onAddPlaceClick: () -> Unit,
) {
  val colors = LocalJ1itColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(colors.background)
      .statusBarsPadding()
      .padding(horizontal = 16.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable { onToggleMenu(true) },
          contentAlignment = Alignment.Center,
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(3) {
              Box(
                modifier = Modifier
                  .width(16.dp)
                  .height(2.dp)
                  .clip(BentoPillShape)
                  .background(colors.ink),
              )
            }
          }
        }

        DropdownMenu(
          expanded = showMenu,
          onDismissRequest = { onToggleMenu(false) },
          modifier = Modifier.background(colors.surface),
        ) {
          DropdownMenuItem(
            text = {
              Text(
                text = if (isImportingSheet) "Đang đồng bộ Sheet..." else "Cập nhật Google Sheet",
                fontWeight = FontWeight.Medium,
                color = colors.ink,
              )
            },
            enabled = !isImportingSheet,
            onClick = {
              onToggleMenu(false)
              onImportSheet()
            },
          )
          DropdownMenuItem(
            text = {
              Text(
                text = "Làm mới vòng quay",
                fontWeight = FontWeight.Medium,
                color = colors.ink,
              )
            },
            enabled = !isSpinning,
            onClick = {
              onToggleMenu(false)
              onResetWheel()
            },
          )
          DropdownMenuItem(
            text = {
              Text(
                text = if (soundEnabled) "Âm thanh: Đang bật" else "Âm thanh: Đang tắt",
                fontWeight = FontWeight.Medium,
                color = colors.ink,
              )
            },
            onClick = {
              onToggleMenu(false)
              onToggleSound()
            },
          )
          DropdownMenuItem(
            text = {
              Text(
                text = if (isReminderEnabled) "Nhắc giờ ăn: Bật (11:30 & 18:00)" else "Nhắc giờ ăn: Tắt",
                fontWeight = FontWeight.Medium,
                color = colors.ink,
              )
            },
            onClick = {
              onToggleMenu(false)
              onToggleReminder()
            },
          )
          DropdownMenuItem(
            text = {
              Text(
                text = if (isDarkMode) "Giao diện: Chuyển sang Sáng" else "Giao diện: Chuyển sang Tối",
                fontWeight = FontWeight.Medium,
                color = colors.ink,
              )
            },
            onClick = {
              onToggleMenu(false)
              onToggleDarkMode()
            },
          )
        }
      }

      CrispAppLogo(
        resId = R.drawable.ic_launcher_art,
        contentDescription = "J1IT",
        modifier = Modifier.size(34.dp),
      )

      Column {
        Text(
          text = "J1IT",
          fontWeight = FontWeight.ExtraBold,
          fontSize = 18.sp,
          color = colors.ink,
        )
        Text(
          text = "$placeCount địa điểm",
          fontSize = 11.sp,
          color = colors.muted,
        )
      }
    }

    BentoChip(
      label = "+ Thêm",
      selected = true,
      selectedColor = colors.primary,
      selectedTextColor = Color.White,
      onClick = onAddPlaceClick,
    )
  }
}

@Composable
private fun CompactFilterStrip(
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
  val colors = LocalJ1itColors.current
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BentoChip(
        label = "Tất cả",
        selected = selectedCategory == null,
        onClick = { onSelectCategory(null) },
      )
      BentoChip(
        label = "Ăn uống",
        selected = selectedCategory == PlaceCategory.FOOD,
        selectedColor = colors.primary,
        selectedTextColor = Color.White,
        onClick = { onSelectCategory(PlaceCategory.FOOD) },
      )
      BentoChip(
        label = "Nước & Chơi",
        selected = selectedCategory == PlaceCategory.HANGOUT,
        selectedColor = colors.indigo,
        selectedTextColor = Color.White,
        onClick = { onSelectCategory(PlaceCategory.HANGOUT) },
      )
      BentoChip(
        label = "Chưa đi",
        selected = onlyUnvisited,
        selectedColor = colors.amber,
        selectedTextColor = Color(0xFF18181B),
        onClick = onToggleUnvisited,
      )
      BentoChip(
        label = when {
          isLocating -> "Đang tìm GPS..."
          hasRealGps -> "GPS ✓"
          else -> "Bật GPS"
        },
        selected = hasRealGps,
        selectedColor = colors.mint,
        selectedTextColor = Color.White,
        onClick = onRefreshGps,
      )
      listOf(2.0 to "<2 km", 5.0 to "<5 km", 10.0 to "<10 km", 0.0 to "Mọi nơi").forEach { (km, label) ->
        BentoChip(
          label = label,
          selected = maxRadiusKm == km,
          selectedColor = colors.sky,
          selectedTextColor = Color.White,
          onClick = { onSelectRadius(km) },
        )
      }
    }

    if (availableTags.isNotEmpty() || excludedCount > 0) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (excludedCount > 0) {
          BentoChip(
            label = "Đã ẩn $excludedCount ✕",
            selected = true,
            selectedColor = colors.danger,
            selectedTextColor = Color.White,
            onClick = onResetExclusions,
          )
        }
        availableTags.forEach { tag ->
          BentoChip(
            label = "#$tag",
            selected = selectedTag == tag,
            selectedColor = colors.amber,
            selectedTextColor = Color(0xFF18181B),
            onClick = { onSelectTag(if (selectedTag == tag) null else tag) },
          )
        }
      }
    }
  }
}

@Composable
private fun ModernLuckyWheel(
  candidates: List<WheelCandidate>,
  rotationProvider: () -> Float,
  isSpinning: Boolean,
  onSpinClick: () -> Unit,
) {
  val colors = LocalJ1itColors.current
  val textMeasurer = rememberTextMeasurer()
  val canSpin = !isSpinning && candidates.isNotEmpty()
  val fontSize = when {
    candidates.size > 28 -> 7.sp
    candidates.size > 18 -> 8.5.sp
    else -> 11.sp
  }
  val maxChars = when {
    candidates.size > 28 -> 8
    candidates.size > 18 -> 10
    else -> 12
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
          fontSize = fontSize,
          fontWeight = FontWeight.Bold,
        ),
      )
    }
  }

  val pulseTransition = rememberInfiniteTransition(label = "modernPulse")
  val pulseScale by pulseTransition.animateFloat(
    initialValue = 1f,
    targetValue = 1.07f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 850),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "modernOrbScale",
  )

  Box(
    modifier = Modifier.size(324.dp),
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

      // Outer ambient ring
      drawCircle(color = colors.surface, radius = radius + 11f, center = center)
      drawCircle(color = colors.border, radius = radius + 11f, center = center, style = Stroke(width = 3f))

      val rimRadius = radius + 5.5f
      for (i in 0 until 20) {
        val angleRad = Math.toRadians(i * 18.0)
        val rx = center.x + (rimRadius * cos(angleRad)).toFloat()
        val ry = center.y + (rimRadius * sin(angleRad)).toFloat()
        val lit = (i + ledPhase) % 2 == 0
        drawCircle(
          color = if (lit) colors.amber else colors.primary.copy(alpha = 0.55f),
          radius = if (isSpinning && lit) 4.2f else 3f,
          center = Offset(rx, ry),
        )
      }

      if (candidates.isEmpty()) {
        drawArc(
          color = colors.surfaceElevated,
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
            color = ModernWheelPalette[idx % ModernWheelPalette.size],
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
          )
          drawArc(
            color = Color.White.copy(alpha = 0.45f),
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = true,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 2f),
          )

          val midAngle = startAngle + sweep / 2f
          val measured = measuredLabels[idx]
          rotate(degrees = midAngle, pivot = center) {
            val textTopLeft = Offset(
              x = center.x + radius * 0.35f,
              y = center.y - measured.size.height / 2f,
            )
            drawText(textLayoutResult = measured, topLeft = textTopLeft)
          }
        }
      }
    }

    // Top Pointer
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
        moveTo(cx, 30f)
        lineTo(cx - 15f, 2f)
        lineTo(cx + 15f, 2f)
        close()
      }
      drawPath(pointer, color = colors.ink)
      drawPath(pointer, color = Color.White, style = Stroke(width = 3f))
    }

    // Center Spin Orb
    Box(
      modifier = Modifier
        .size(86.dp)
        .graphicsLayer {
          val s = if (canSpin) pulseScale else 1f
          scaleX = s
          scaleY = s
        }
        .shadow(10.dp, CircleShape)
        .clip(CircleShape)
        .background(
          if (canSpin) {
            Brush.linearGradient(listOf(colors.primary, colors.amber))
          } else {
            Brush.linearGradient(listOf(colors.surfaceElevated, colors.surfaceElevated))
          }
        )
        .border(4.dp, Color.White, CircleShape)
        .clickable(enabled = canSpin, onClick = onSpinClick),
      contentAlignment = Alignment.Center,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = if (isSpinning) "..." else "QUAY",
          fontWeight = FontWeight.ExtraBold,
          fontSize = 17.sp,
          color = if (canSpin) Color.White else colors.muted,
        )
        Text(
          text = "${candidates.size} nơi",
          fontWeight = FontWeight.SemiBold,
          fontSize = 10.sp,
          color = if (canSpin) Color.White.copy(alpha = 0.9f) else colors.muted,
        )
      }
    }
  }
}

@Composable
private fun FloatingBottomBar(
  activeTab: BottomNavTab,
  placeCount: Int,
  level: Int,
  onSelectTab: (BottomNavTab) -> Unit,
) {
  val colors = LocalJ1itColors.current
  val haptic = LocalHapticFeedback.current
  val items = listOf(
    Triple(BottomNavTab.COMBO, NavIconType.COMBO, "Combo"),
    Triple(BottomNavTab.PLACES, NavIconType.LIST, "Quán($placeCount)"),
    Triple(BottomNavTab.WHEEL, NavIconType.WHEEL, "Bánh xe"),
    Triple(BottomNavTab.PASSPORT, NavIconType.TROPHY, "Lv.$level"),
    Triple(BottomNavTab.SHEET_CLOUD, NavIconType.CLOUD, "Cloud"),
  )

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .navigationBarsPadding()
      .padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .shadow(12.dp, RoundedCornerShape(26.dp))
        .clip(RoundedCornerShape(26.dp))
        .background(colors.surface)
        .border(1.dp, colors.border, RoundedCornerShape(26.dp))
        .padding(horizontal = 8.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items.forEach { (tab, iconType, label) ->
        val isCenter = tab == BottomNavTab.WHEEL
        val selected = activeTab == tab
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
          targetValue = when {
            isPressed -> 0.88f
            selected -> 1.05f
            else -> 1f
          },
          animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
          label = "floatingNavScale",
        )

        val tint = when {
          isCenter -> Color.White
          selected -> colors.primary
          else -> colors.muted
        }

        Column(
          modifier = Modifier
            .weight(if (isCenter) 1.15f else 1f)
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
            }
            .clip(RoundedCornerShape(18.dp))
            .then(
              if (isCenter) {
                Modifier
                  .background(
                    Brush.linearGradient(
                      if (selected) listOf(colors.primary, colors.amber)
                      else listOf(colors.primary.copy(alpha = 0.78f), colors.amber.copy(alpha = 0.78f))
                    ),
                    RoundedCornerShape(18.dp),
                  )
                  .padding(vertical = 8.dp)
              } else {
                Modifier
                  .background(
                    if (selected) colors.primary.copy(alpha = 0.12f) else Color.Transparent,
                    RoundedCornerShape(16.dp),
                  )
                  .padding(vertical = 7.dp)
              }
            )
            .clickable(
              interactionSource = interactionSource,
              indication = null,
            ) {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSelectTab(tab)
            },
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          NavVectorIcon(type = iconType, tint = tint)
          Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = if (selected || isCenter) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}

@Composable
private fun WinnerPopupCard(
  candidate: WheelCandidate,
  activeQuest: String?,
  onCompleteQuest: () -> Unit,
  onSkip: () -> Unit,
  onEat: () -> Unit,
  onShare: () -> Unit,
  onOpenUrl: (String) -> Unit,
) {
  val colors = LocalJ1itColors.current
  val kindLabel = if (candidate.place.category == PlaceCategory.HANGOUT) "Nước & Đi chơi" else "Quán ăn"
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
    List(20) { idx ->
      val angle = (idx * 18.0) * Math.PI / 180.0
      Triple(cos(angle).toFloat(), sin(angle).toFloat(), ModernWheelPalette[idx % ModernWheelPalette.size])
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
        val dist = t * (size.minDimension * 0.68f)
        val alpha = (1f - t).coerceIn(0f, 1f)
        burstParticles.forEach { (dx, dy, col) ->
          drawCircle(
            color = col.copy(alpha = alpha),
            radius = 6f,
            center = Offset(cx + dx * dist, cy + dy * dist),
          )
        }
      }
    }

    BentoCard(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.surface,
      elevation = 14.dp,
      contentPadding = PaddingValues(18.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .clip(BentoPillShape)
              .background(colors.mint.copy(alpha = 0.16f))
              .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = "$kindLabel$distanceLabel",
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              color = colors.mint,
            )
          }
          Text(
            text = "CHỐT ĐƠN ★",
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.amber,
          )
        }

        Text(
          text = candidate.place.name,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 20.sp,
          color = colors.ink,
        )
        Text(
          text = candidate.place.address,
          fontSize = 13.sp,
          color = colors.muted,
        )
        candidate.place.notes?.let { notes ->
          Text(
            text = notes,
            fontSize = 12.sp,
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
            BentoChip(
              label = if (isHttpUrl) "Xem Review ↗" else "Tìm Review ↗",
              selected = true,
              selectedColor = colors.amber,
              selectedTextColor = Color(0xFF18181B),
              onClick = { onOpenUrl(targetUrl) },
            )
          }
          BentoChip(
            label = "Chia sẻ ↗",
            selected = false,
            onClick = onShare,
          )
        }

        activeQuest?.let { quest ->
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(colors.surfaceElevated)
              .padding(12.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "MINI QUEST (+20 XP)",
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 10.sp,
                  color = colors.amber,
                )
                Text(
                  text = quest,
                  fontSize = 12.sp,
                  color = colors.ink,
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
              BentoChip(
                label = "Xong!",
                selected = true,
                selectedColor = colors.mint,
                selectedTextColor = Color.White,
                onClick = onCompleteQuest,
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          BentoButton(
            text = "Quay lại",
            onClick = onSkip,
            containerColor = colors.surfaceElevated,
            contentColor = colors.ink,
            modifier = Modifier.weight(1f),
          )
          BentoButton(
            text = "Đi ngay ↗",
            onClick = onEat,
            containerColor = colors.mint,
            contentColor = Color.White,
            modifier = Modifier.weight(1.2f),
          )
        }
      }
    }
  }
}

@Composable
private fun ReactionOverlay(type: ReactionType) {
  val colors = LocalJ1itColors.current
  val progress = remember { Animatable(0f) }
  LaunchedEffect(type) {
    progress.snapTo(0f)
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = if (type == ReactionType.CELEBRATE) 750 else 550),
    )
  }

  val particles = remember(type) {
    List(28) { idx ->
      Triple(
        (idx * 37 % 100) / 100f,
        0.1f + (idx * 19 % 50) / 100f,
        ModernWheelPalette[idx % ModernWheelPalette.size],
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
          val particleColor = if (type == ReactionType.CELEBRATE) color else colors.sky
          drawCircle(
            color = particleColor,
            radius = if (type == ReactionType.CELEBRATE) 7f else 5f,
            center = Offset(x, y),
          )
        }
      }

      BentoCard(
        backgroundColor = if (type == ReactionType.CELEBRATE) colors.amber else colors.surface,
        contentPadding = PaddingValues(20.dp),
      ) {
        val textInk = if (type == ReactionType.CELEBRATE) Color(0xFF18181B) else colors.ink
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = if (type == ReactionType.CELEBRATE) "CHỐT KÈO THÀNH CÔNG!" else "HẸN LẦN SAU!",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            color = textInk,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = if (type == ReactionType.CELEBRATE) {
              "Đang mở Google Maps dẫn đường..."
            } else {
              "Quay tiếp để tìm chỗ ưng ý hơn nhé!"
            },
            fontSize = 13.sp,
            color = textInk.copy(alpha = 0.85f),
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
  val colors = LocalJ1itColors.current
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    BentoCard(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.indigo,
      borderColor = colors.indigo,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Combo Lịch Trình 3 Điểm",
          fontWeight = FontWeight.ExtraBold,
          fontSize = 17.sp,
          color = Color.White,
        )
        Text(
          text = "Tự động ghép chuỗi Ăn → Uống → Đi chơi gần nhau (< 3 km)",
          fontSize = 12.sp,
          color = Color.White.copy(alpha = 0.88f),
        )
      }
    }

    if (stops.isEmpty()) {
      BentoCard(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = "Bấm Quay Combo bên dưới để tạo lịch trình ngẫu nhiên!",
          fontSize = 13.sp,
          color = colors.muted,
        )
      }
    } else {
      stops.forEachIndexed { idx, stop ->
        BentoCard(
          modifier = Modifier.fillMaxWidth(),
          contentPadding = PaddingValues(14.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = stop.stepLabel.uppercase(),
              fontWeight = FontWeight.ExtraBold,
              fontSize = 11.sp,
              color = colors.indigo,
            )
            Text(
              text = stop.candidate.place.name,
              fontWeight = FontWeight.Bold,
              fontSize = 16.sp,
              color = colors.ink,
            )
            Text(
              text = stop.candidate.place.address,
              fontSize = 12.sp,
              color = colors.muted,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              BentoChip(
                label = "Đổi bước này",
                selected = false,
                onClick = { onRerollStep(idx) },
              )
              BentoChip(
                label = "Chỉ đường ↗",
                selected = true,
                selectedColor = colors.mint,
                selectedTextColor = Color.White,
                onClick = { onOpenMaps(stop.candidate.place) },
              )
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (stops.isNotEmpty()) {
        BentoButton(
          text = "Chia sẻ ↗",
          onClick = onShareCombo,
          containerColor = colors.sky,
          modifier = Modifier.weight(1f),
        )
      }
      BentoButton(
        text = "Quay lại Combo",
        onClick = onSpinCombo,
        containerColor = colors.indigo,
        modifier = Modifier.weight(1.3f),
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
  val colors = LocalJ1itColors.current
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
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Địa điểm (${shownPlaces.size}/${allPlaces.size})",
        fontWeight = FontWeight.ExtraBold,
        fontSize = 18.sp,
        color = colors.ink,
      )
      BentoChip(
        label = "+ Thêm mới",
        selected = true,
        selectedColor = colors.primary,
        selectedTextColor = Color.White,
        onClick = onAddPlace,
      )
    }

    OutlinedTextField(
      value = searchQuery,
      onValueChange = onSearchChange,
      label = { Text("Tìm tên quán, hoạt động, địa chỉ...") },
      singleLine = true,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      BentoChip(
        label = "Tất cả",
        selected = categoryFilter == null,
        onClick = { onCategoryFilterChange(null) },
      )
      BentoChip(
        label = "Ăn uống",
        selected = categoryFilter == PlaceCategory.FOOD,
        selectedColor = colors.primary,
        selectedTextColor = Color.White,
        onClick = { onCategoryFilterChange(PlaceCategory.FOOD) },
      )
      BentoChip(
        label = "Nước & Chơi",
        selected = categoryFilter == PlaceCategory.HANGOUT,
        selectedColor = colors.indigo,
        selectedTextColor = Color.White,
        onClick = { onCategoryFilterChange(PlaceCategory.HANGOUT) },
      )
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(bottom = 16.dp),
    ) {
      items(shownPlaces, key = { it.id }) { place ->
        val isVisited = place.notes.orEmpty().contains("Đã đến", ignoreCase = true)
        val isBanned = place.id in excludedIds
        val kind = if (place.category == PlaceCategory.HANGOUT) "Nước & Chơi" else "Ăn uống"
        BentoCard(
          modifier = Modifier.fillMaxWidth(),
          elevation = 2.dp,
          contentPadding = PaddingValues(14.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = place.name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = colors.ink,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = kind,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
              )
            }
            Text(
              text = place.address,
              fontSize = 12.sp,
              color = colors.muted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            place.notes?.let { notes ->
              Text(
                text = notes,
                fontSize = 11.sp,
                color = colors.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              BentoChip(
                label = if (isVisited) "Đã đến ✓" else "Chưa đi",
                selected = isVisited,
                selectedColor = colors.mint,
                selectedTextColor = Color.White,
                fontSize = 11.sp,
                onClick = { onToggleVisited(place, isVisited) },
              )
              BentoChip(
                label = if (isBanned) "Đã ẩn ✕" else "Ẩn hôm nay",
                selected = isBanned,
                selectedColor = colors.danger,
                selectedTextColor = Color.White,
                fontSize = 11.sp,
                onClick = { onToggleBan(place.id) },
              )
              Spacer(modifier = Modifier.weight(1f))
              Text(
                text = "Xóa",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = colors.danger,
                modifier = Modifier
                  .clickable { onDelete(place.id) }
                  .padding(horizontal = 6.dp, vertical = 4.dp),
              )
            }
          }
        }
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
  val colors = LocalJ1itColors.current
  val visited = allPlaces.filter { it.notes.orEmpty().contains("Đã đến", ignoreCase = true) }
  val fiveStars = visited.filter { it.notes.orEmpty().contains("5/5★") }
  val level = 1 + questXp / 100
  val rankTitle = when {
    level >= 5 -> "Huyền thoại ẩm thực"
    level >= 3 -> "Thổ địa sành sỏi"
    level >= 2 -> "Nhà thám hiểm"
    else -> "Tân binh J1IT"
  }
  val badges = buildList {
    if (visited.isNotEmpty()) add("Khởi hành (${visited.size} nơi)")
    if (fiveStars.isNotEmpty()) add("Gu sành ăn (${fiveStars.size} quán 5★)")
    if (questsDone >= 3) add("Thợ săn Quest ($questsDone)")
    if (comboCount >= 1) add("Bậc thầy Combo ($comboCount)")
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    BentoCard(
      modifier = Modifier.fillMaxWidth(),
      backgroundColor = colors.amber,
      borderColor = colors.amber,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Hộ chiếu Khám Phá • Level $level",
          fontWeight = FontWeight.ExtraBold,
          fontSize = 17.sp,
          color = Color(0xFF18181B),
        )
        Text(
          text = "Danh hiệu: $rankTitle",
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp,
          color = Color(0xFF18181B).copy(alpha = 0.85f),
        )
      }
    }

    BentoCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BentoProgressBar(progress = (questXp % 100) / 100f)
        Text(
          text = "XP: $questXp (${questXp % 100}/100 lên cấp) • Quest xong: $questsDone",
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
          color = colors.ink,
        )
        Text(
          text = "Đã khám phá: ${visited.size}/${allPlaces.size} địa điểm",
          fontSize = 12.sp,
          color = colors.muted,
        )
      }
    }

    if (badges.isNotEmpty()) {
      BentoCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "Huy hiệu đã mở khóa",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = colors.ink,
          )
          badges.forEach { badge ->
            Text(
              text = "★ $badge",
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              color = colors.mint,
            )
          }
        }
      }
    }

    Text(
      text = "Nhật ký đã đến (${visited.size})",
      fontWeight = FontWeight.Bold,
      fontSize = 15.sp,
      color = colors.ink,
    )

    if (visited.isEmpty()) {
      Text(
        text = "Chưa có địa điểm nào được xác nhận \"Đã đến\".",
        fontSize = 12.sp,
        color = colors.muted,
      )
    } else {
      visited.forEach { place ->
        BentoCard(
          modifier = Modifier.fillMaxWidth(),
          elevation = 2.dp,
          contentPadding = PaddingValues(14.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = place.name,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = colors.ink,
              )
              place.notes?.let { n ->
                Text(
                  text = n,
                  fontSize = 11.sp,
                  color = colors.muted,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            BentoChip(
              label = "Đi lại ↗",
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
  val colors = LocalJ1itColors.current
  var sheetName by remember { mutableStateOf("") }
  var sheetUrl by remember(currentUrl) { mutableStateOf(currentUrl) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    BentoCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Bộ Google Sheet (${profiles.size})",
          fontWeight = FontWeight.ExtraBold,
          fontSize = 15.sp,
          color = colors.ink,
        )
        profiles.forEach { profile ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            BentoChip(
              label = profile.name,
              selected = profile.url == currentUrl,
              selectedColor = colors.mint,
              selectedTextColor = Color.White,
              onClick = { onSelectProfile(profile) },
              modifier = Modifier.weight(1f),
            )
            if (profiles.size > 1) {
              Text(
                text = "Xóa",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = colors.danger,
                modifier = Modifier
                  .clickable { onDeleteProfile(profile.id) }
                  .padding(horizontal = 6.dp),
              )
            }
          }
        }
        OutlinedTextField(
          value = sheetName,
          onValueChange = { sheetName = it },
          label = { Text("Tên gợi nhớ (vd: Nha Trang, Cafe)") },
          singleLine = true,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = sheetUrl,
          onValueChange = { sheetUrl = it },
          label = { Text("Link Google Sheet") },
          maxLines = 2,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        )
        BentoButton(
          text = if (isImportingSheet) "Đang nạp Sheet..." else "Lưu & Nạp Sheet",
          enabled = sheetUrl.isNotBlank() && !isImportingSheet,
          onClick = { onAddAndImport(sheetName, sheetUrl) },
          containerColor = colors.mint,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    BentoCard(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Google Account & Cloud Backup",
          fontWeight = FontWeight.ExtraBold,
          fontSize = 15.sp,
          color = colors.sky,
        )
        if (user == null) {
          Text(
            text = "Đăng nhập Google để sao lưu $placeCount địa điểm lên Google Drive Cloud.",
            fontSize = 12.sp,
            color = colors.muted,
          )
          BentoButton(
            text = "Đăng nhập bằng Google",
            onClick = onGoogleSignIn,
            containerColor = colors.sky,
            modifier = Modifier.fillMaxWidth(),
          )
        } else {
          Text(
            text = user.displayName,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = colors.ink,
          )
          user.email?.let {
            Text(text = it, fontSize = 12.sp, color = colors.muted)
          }
          BentoButton(
            text = if (isCloudBusy) "Đang xử lý..." else "Tải lên Cloud ($placeCount)",
            onClick = onUploadCloud,
            enabled = !isCloudBusy,
            containerColor = colors.mint,
            modifier = Modifier.fillMaxWidth(),
          )
          BentoButton(
            text = "Khôi phục từ Cloud",
            onClick = onRestoreCloud,
            enabled = !isCloudBusy,
            containerColor = colors.surfaceElevated,
            contentColor = colors.ink,
            modifier = Modifier.fillMaxWidth(),
          )
          BentoButton(
            text = "Đăng xuất",
            onClick = onSignOut,
            containerColor = colors.danger,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        authMessage?.let { msg ->
          Text(
            text = msg,
            fontSize = 12.sp,
            color = colors.mint,
          )
        }
      }
    }
  }
}

@Composable
private fun RatePlaceModal(
  place: Place,
  onDismiss: () -> Unit,
  onSave: (Int, String) -> Unit,
) {
  val colors = LocalJ1itColors.current
  var stars by remember { mutableIntStateOf(5) }
  var comment by remember { mutableStateOf("") }

  BentoModal(
    title = "Đánh giá địa điểm",
    accentColor = colors.amber,
    onDismiss = onDismiss,
  ) {
    Text(
      text = place.name,
      fontWeight = FontWeight.Bold,
      fontSize = 15.sp,
      color = colors.ink,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      (1..5).forEach { value ->
        BentoChip(
          label = "${value}★",
          selected = value <= stars,
          selectedColor = colors.amber,
          selectedTextColor = Color(0xFF18181B),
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
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BentoButton(
        text = "Hủy",
        onClick = onDismiss,
        containerColor = colors.surfaceElevated,
        contentColor = colors.ink,
        modifier = Modifier.weight(1f),
      )
      BentoButton(
        text = "Lưu (+15 XP)",
        onClick = { onSave(stars, comment) },
        containerColor = colors.mint,
        modifier = Modifier.weight(1.2f),
      )
    }
  }
}

@Composable
private fun AddPlaceModal(
  isGoogleSignedIn: Boolean,
  onDismiss: () -> Unit,
  onAdd: (String, String, PlaceCategory, String?, String?, List<String>, Boolean) -> Unit,
) {
  val colors = LocalJ1itColors.current
  var name by remember { mutableStateOf("") }
  var address by remember { mutableStateOf("") }
  var dish by remember { mutableStateOf("") }
  var reviewUrl by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(PlaceCategory.FOOD) }
  var selectedTags by remember { mutableStateOf(setOf<String>()) }
  var syncToSheet by remember { mutableStateOf(false) }

  val presetTags = listOf("Đi chơi", "Trong nhà", "Ngoài trời", "Nhóm bạn", "Hẹn hò", "Tối/Đêm")

  BentoModal(
    title = "Thêm địa điểm mới",
    accentColor = colors.primary,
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
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = address,
        onValueChange = { address = it },
        label = { Text("Địa chỉ *") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BentoChip(
          label = "Ăn uống",
          selected = category == PlaceCategory.FOOD,
          selectedColor = colors.primary,
          selectedTextColor = Color.White,
          onClick = { category = PlaceCategory.FOOD },
          modifier = Modifier.weight(1f),
        )
        BentoChip(
          label = "Nước & Chơi",
          selected = category == PlaceCategory.HANGOUT,
          selectedColor = colors.indigo,
          selectedTextColor = Color.White,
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
          BentoChip(
            label = "#$tag",
            selected = active,
            selectedColor = colors.amber,
            selectedTextColor = Color(0xFF18181B),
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
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
        value = reviewUrl,
        onValueChange = { reviewUrl = it },
        label = { Text("Link review TikTok/FB (tùy chọn)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )
      BentoChip(
        label = if (syncToSheet) "Ghi thêm vào Google Sheet ✓" else "Ghi thêm vào Google Sheet",
        selected = syncToSheet,
        selectedColor = colors.mint,
        selectedTextColor = Color.White,
        onClick = {
          if (isGoogleSignedIn) {
            syncToSheet = !syncToSheet
          }
        },
      )
      if (!isGoogleSignedIn) {
        Text(
          text = "(Đăng nhập Google ở tab Cloud để bật ghi ngược vào Sheet)",
          fontSize = 11.sp,
          color = colors.muted,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        BentoButton(
          text = "Hủy",
          onClick = onDismiss,
          containerColor = colors.surfaceElevated,
          contentColor = colors.ink,
          modifier = Modifier.weight(1f),
        )
        BentoButton(
          text = "Lưu",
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
