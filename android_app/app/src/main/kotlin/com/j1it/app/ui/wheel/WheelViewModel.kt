package com.j1it.app.ui.wheel

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.j1it.app.data.GoogleSheetClient
import com.j1it.app.rust.J1itEngine
import com.j1it.app.rust.NewPlace
import com.j1it.app.rust.Place
import com.j1it.app.rust.PlaceCategory
import com.j1it.app.rust.WheelCandidate
import com.j1it.app.sync.AuthPrefs
import com.j1it.app.sync.DriveAuthOutcome
import com.j1it.app.sync.GoogleAuthHelper
import com.j1it.app.sync.GoogleDriveBackup
import com.j1it.app.sync.GoogleSheetWriter
import com.j1it.app.sync.ReminderScheduler
import com.j1it.app.sync.SheetProfile
import com.j1it.app.sync.SignedInUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PendingDriveAction {
  UPLOAD,
  RESTORE,
}

data class PendingSheetAppend(
  val sheetUrl: String,
  val name: String,
  val dish: String,
  val address: String,
  val reviewUrl: String,
)

data class ComboStop(
  val stepLabel: String,
  val candidate: WheelCandidate,
)

data class DistrictProgress(
  val areaName: String,
  val visitedCount: Int,
  val totalCount: Int,
)

data class WheelUiState(
  val candidates: List<WheelCandidate> = emptyList(),
  val allPlaces: List<Place> = emptyList(),
  val selectedCategory: PlaceCategory? = null,
  val selectedTag: String? = null,
  val availableTags: List<String> = emptyList(),
  val maxRadiusKm: Double = 0.0,
  val onlyUnvisited: Boolean = false,
  val soundEnabled: Boolean = true,
  val isDarkMode: Boolean = false,
  val isReminderEnabled: Boolean = false,
  val excludedIds: List<String> = emptyList(),
  val pickedCandidate: WheelCandidate? = null,
  val pickedIndex: Int? = null,
  val lastNavigatedPlace: Place? = null,
  val isSpinning: Boolean = false,
  val spinTriggerId: Int = 0,
  val comboTour: List<ComboStop> = emptyList(),
  val activeQuest: String? = null,
  val questXp: Int = 0,
  val questsDone: Int = 0,
  val comboCount: Int = 0,
  val streakDays: Int = 0,
  val recentSpins: List<Place> = emptyList(),
  val petSnacks: Int = 2,
  val petFeedCount: Int = 0,
  val petType: Int = 0,
  val districtMastery: List<DistrictProgress> = emptyList(),
  val userLat: Double = 0.0,
  val userLng: Double = 0.0,
  val hasRealGps: Boolean = false,
  val isLocating: Boolean = false,
  val sheetUrl: String = GoogleSheetClient.DEFAULT_SHEET_URL,
  val sheetProfiles: List<SheetProfile> = emptyList(),
  val isImportingSheet: Boolean = false,
  val statusMessage: String? = null,
  val currentUser: SignedInUser? = null,
  val isCloudBusy: Boolean = false,
  val authMessage: String? = null,
  val pendingDriveConsent: PendingIntent? = null,
  val pendingSheetsConsent: PendingIntent? = null,
  val errorMessage: String? = null,
)

class WheelViewModel(application: Application) : AndroidViewModel(application) {
  private val dbPath = application.filesDir.resolve("j1it.db").absolutePath
  private val engine: J1itEngine by lazy {
    System.loadLibrary("j1it_core")
    J1itEngine(dbPath)
  }

  private val _uiState = MutableStateFlow(WheelUiState())
  val uiState: StateFlow<WheelUiState> = _uiState.asStateFlow()

  private var geocodeJob: Job? = null
  private var pendingDriveAction: PendingDriveAction = PendingDriveAction.UPLOAD
  private var pendingSheetAppend: PendingSheetAppend? = null

  init {
    val savedUser = AuthPrefs.getUser(application)
    val savedSheet = AuthPrefs.getSheetUrl(application)
    val profiles = AuthPrefs.getSheetProfiles(application)
    val darkMode = AuthPrefs.isDarkMode(application)
    _uiState.update {
      it.copy(
        currentUser = savedUser,
        sheetUrl = savedSheet,
        sheetProfiles = profiles,
        isDarkMode = darkMode,
        isReminderEnabled = AuthPrefs.isReminderEnabled(application),
        questXp = AuthPrefs.getQuestXp(application),
        questsDone = AuthPrefs.getQuestsDone(application),
        comboCount = AuthPrefs.getComboCount(application),
        streakDays = AuthPrefs.getStreakDays(application),
        petSnacks = AuthPrefs.getPetSnacks(application),
        petFeedCount = AuthPrefs.getPetFeedCount(application),
        petType = AuthPrefs.getPetType(application),
      )
    }

    viewModelScope.launch {
      loadInitialOrImportSheet(savedSheet)
    }
    viewModelScope.launch {
      refreshGpsInternal()
      refreshData()
      startBackgroundGeocoding()
    }
  }

  fun toggleDarkMode() {
    val next = !_uiState.value.isDarkMode
    AuthPrefs.setDarkMode(getApplication(), next)
    _uiState.update { it.copy(isDarkMode = next) }
  }

  fun setReminderEnabled(enabled: Boolean) {
    val ctx = getApplication<Application>()
    AuthPrefs.setReminderEnabled(ctx, enabled)
    if (enabled) {
      ReminderScheduler.scheduleDailyReminders(ctx)
    } else {
      ReminderScheduler.cancelReminders(ctx)
    }
    _uiState.update {
      it.copy(
        isReminderEnabled = enabled,
        statusMessage = if (enabled) {
          "Đã bật nhắc giờ ăn lúc 11:30 & 18:00 mỗi ngày ⏰"
        } else {
          "Đã tắt nhắc giờ ăn."
        },
      )
    }
  }

  fun refreshGpsLocation() {
    viewModelScope.launch {
      refreshGpsInternal()
      refreshData()
      startBackgroundGeocoding()
    }
  }

  private suspend fun refreshGpsInternal() {
    _uiState.update { it.copy(isLocating = true) }
    val loc = LocationHelper.getCurrentOrLastLocation(getApplication())
    if (loc != null) {
      _uiState.update {
        it.copy(
          userLat = loc.latitude,
          userLng = loc.longitude,
          hasRealGps = true,
          isLocating = false,
        )
      }
    } else {
      _uiState.update { it.copy(isLocating = false) }
    }
  }

  private suspend fun loadInitialOrImportSheet(sheetUrl: String) {
    val existingResult = runCatching {
      withContext(Dispatchers.IO) { engine.listPlaces(null) }
    }
    if (existingResult.isFailure) {
      _uiState.update { it.copy(errorMessage = formatError(existingResult.exceptionOrNull()!!)) }
      return
    }

    val existing = existingResult.getOrThrow()
    if (existing.isEmpty()) {
      importSheet(sheetUrl)
    } else {
      refreshData()
      startBackgroundGeocoding()
    }
  }

  fun addAndSelectSheetProfile(name: String, url: String) {
    val ctx = getApplication<Application>()
    val cleanUrl = url.trim()
    val cleanName = name.trim().ifEmpty { "Sheet ${ _uiState.value.sheetProfiles.size + 1 }" }
    val existing = _uiState.value.sheetProfiles
    val updated = if (existing.any { it.url == cleanUrl }) {
      existing
    } else {
      existing + SheetProfile(
        id = "sheet_${System.currentTimeMillis()}",
        name = cleanName,
        url = cleanUrl,
      )
    }
    AuthPrefs.saveSheetProfiles(ctx, updated)
    _uiState.update { it.copy(sheetProfiles = updated) }
    importSheet(cleanUrl)
  }

  fun deleteSheetProfile(id: String) {
    val ctx = getApplication<Application>()
    val updated = _uiState.value.sheetProfiles.filterNot { it.id == id }
    if (updated.isEmpty()) return
    AuthPrefs.saveSheetProfiles(ctx, updated)
    _uiState.update { it.copy(sheetProfiles = updated) }
  }

  fun importSheet(url: String) {
    if (_uiState.value.isImportingSheet) return
    val ctx = getApplication<Application>()
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return

    _uiState.update {
      it.copy(
        isImportingSheet = true,
        statusMessage = "Đang tải dữ liệu từ Google Sheet...",
        pickedCandidate = null,
        pickedIndex = null,
      )
    }

    viewModelScope.launch {
      val result = runCatching {
        val csv = GoogleSheetClient.fetchCsv(trimmed).getOrThrow()
        val count = withContext(Dispatchers.IO) { engine.importSheetCsv(csv) }
        AuthPrefs.saveSheetUrl(ctx, trimmed)
        count
      }

      result.onSuccess { count ->
        _uiState.update {
          it.copy(
            isImportingSheet = false,
            sheetUrl = trimmed,
            excludedIds = emptyList(),
            statusMessage = "Đã nạp $count quán từ Google Sheet ✓",
          )
        }
        refreshData()
        startBackgroundGeocoding()
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isImportingSheet = false,
            errorMessage = formatError(err),
            statusMessage = null,
          )
        }
      }
    }
  }

  private fun startBackgroundGeocoding() {
    geocodeJob?.cancel()
    geocodeJob = viewModelScope.launch(Dispatchers.IO) {
      val ctx = getApplication<Application>()
      val places = runCatching { engine.listPlaces(null) }.getOrNull() ?: return@launch
      val unresolved = places.filter {
        kotlin.math.abs(it.latitude) < 0.0001 && kotlin.math.abs(it.longitude) < 0.0001
      }
      if (unresolved.isEmpty()) return@launch

      var updatedAny = false
      for (place in unresolved) {
        val coords = LocationHelper.geocodeAddress(ctx, place.address)
          ?: LocationHelper.geocodeAddress(ctx, "${place.name}, ${place.address}")
        if (coords != null) {
          runCatching { engine.updatePlaceCoords(place.id, coords.first, coords.second) }
          updatedAny = true
        }
      }
      if (updatedAny) {
        refreshData()
      }
    }
  }

  fun setCategory(category: PlaceCategory?) {
    _uiState.update {
      it.copy(selectedCategory = category, pickedCandidate = null, pickedIndex = null)
    }
    refreshData()
  }

  fun setTagFilter(tag: String?) {
    _uiState.update {
      it.copy(selectedTag = tag, pickedCandidate = null, pickedIndex = null)
    }
    refreshData()
  }

  fun toggleBanPlace(id: String) {
    _uiState.update { state ->
      val next = if (id in state.excludedIds) {
        state.excludedIds - id
      } else {
        state.excludedIds + id
      }
      state.copy(excludedIds = next, pickedCandidate = null, pickedIndex = null)
    }
    refreshData()
  }

  fun setRadiusKm(radiusKm: Double) {
    _uiState.update {
      it.copy(maxRadiusKm = radiusKm, pickedCandidate = null, pickedIndex = null)
    }
    refreshData()
  }

  fun setOnlyUnvisited(onlyUnvisited: Boolean) {
    _uiState.update {
      it.copy(onlyUnvisited = onlyUnvisited, pickedCandidate = null, pickedIndex = null)
    }
    refreshData()
  }

  fun toggleSound() {
    _uiState.update { it.copy(soundEnabled = !it.soundEnabled) }
  }

  fun addPlaceManual(
    name: String,
    address: String,
    category: PlaceCategory,
    reviewUrl: String?,
    dishNote: String?,
    activityTags: List<String> = emptyList(),
    syncToGoogleSheet: Boolean,
  ) {
    val state = _uiState.value
    val ctx = getApplication<Application>()
    viewModelScope.launch {
      runCatching {
        val geocoded = LocationHelper.geocodeAddress(ctx, address)
          ?: LocationHelper.geocodeAddress(ctx, "$name, $address")
        val lat = geocoded?.first ?: state.userLat
        val lng = geocoded?.second ?: state.userLng
        val noteParts = buildList {
          dishNote?.trim()?.takeIf { it.isNotEmpty() }?.let { add("Món: $it") }
          if (activityTags.isNotEmpty()) {
            add("Tag: ${activityTags.joinToString(", ")}")
          }
        }
        val combinedNotes = noteParts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        withContext(Dispatchers.IO) {
          engine.addPlace(
            NewPlace(
              name = name,
              address = address,
              latitude = lat,
              longitude = lng,
              category = category,
              imagePath = null,
              tiktokUrl = reviewUrl?.trim()?.takeIf { it.isNotEmpty() },
              facebookUrl = null,
              notes = combinedNotes,
            )
          )
        }
      }.onSuccess {
        _uiState.update { it.copy(statusMessage = "Đã thêm quán \"$name\" vào vòng quay ✓") }
        refreshData()
        if (syncToGoogleSheet) {
          appendRowToActiveSheet(
            PendingSheetAppend(
              sheetUrl = state.sheetUrl,
              name = name,
              dish = dishNote.orEmpty(),
              address = address,
              reviewUrl = reviewUrl.orEmpty(),
            )
          )
        }
      }.onFailure { err ->
        _uiState.update { it.copy(errorMessage = formatError(err)) }
      }
    }
  }

  private fun appendRowToActiveSheet(item: PendingSheetAppend) {
    val ctx = getApplication<Application>()
    pendingSheetAppend = item
    viewModelScope.launch {
      GoogleSheetWriter.authorizeSheets(ctx)
        .onSuccess { outcome ->
          when (outcome) {
            is DriveAuthOutcome.Ready -> executeSheetAppend(outcome.accessToken)
            is DriveAuthOutcome.NeedsConsent -> {
              _uiState.update { it.copy(pendingSheetsConsent = outcome.pendingIntent) }
            }
          }
        }
        .onFailure { err ->
          _uiState.update { it.copy(statusMessage = "Đã lưu trên máy (chưa ghi Sheet: ${formatError(err)})") }
        }
    }
  }

  fun onSheetsConsentResult(data: Intent?) {
    _uiState.update { it.copy(pendingSheetsConsent = null) }
    val ctx = getApplication<Application>()
    GoogleSheetWriter.extractAccessTokenFromResult(ctx, data)
      .onSuccess { token ->
        viewModelScope.launch { executeSheetAppend(token) }
      }
      .onFailure { err ->
        _uiState.update { it.copy(statusMessage = "Chưa ghi được Google Sheet: ${formatError(err)}") }
      }
  }

  fun clearSheetsConsent() {
    pendingSheetAppend = null
    _uiState.update { it.copy(pendingSheetsConsent = null) }
  }

  private suspend fun executeSheetAppend(accessToken: String) {
    val item = pendingSheetAppend ?: return
    pendingSheetAppend = null
    GoogleSheetWriter.appendPlaceRow(
      accessToken = accessToken,
      sheetUrl = item.sheetUrl,
      name = item.name,
      dish = item.dish,
      address = item.address,
      reviewUrl = item.reviewUrl,
    ).onSuccess {
      _uiState.update { it.copy(statusMessage = "Đã thêm \"${item.name}\" vào máy & Google Sheet ✓") }
    }.onFailure { err ->
      _uiState.update { it.copy(statusMessage = "Đã lưu trên máy (${formatError(err)})") }
    }
  }

  fun setPlaceVisited(id: String, visited: Boolean) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) { engine.setPlaceVisited(id, visited) }
      }.onSuccess {
        refreshData()
      }.onFailure { err ->
        _uiState.update { it.copy(errorMessage = formatError(err)) }
      }
    }
  }

  fun rateVisitedPlace(id: String, name: String, rating: Int, comment: String) {
    val ctx = getApplication<Application>()
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          engine.rateVisitedPlace(id, rating.coerceIn(1, 5).toUByte(), comment)
        }
      }.onSuccess {
        val nextXp = AuthPrefs.addQuestXp(ctx, 15)
        val nextSnacks = AuthPrefs.addPetSnacks(ctx, 2)
        _uiState.update {
          it.copy(
            lastNavigatedPlace = null,
            questXp = nextXp,
            petSnacks = nextSnacks,
            questsDone = AuthPrefs.getQuestsDone(ctx),
            statusMessage = "Đã đánh giá \"$name\" ($rating/5★) +15 XP, +2 Bánh Pet ✓",
          )
        }
        refreshData()
      }.onFailure { err ->
        _uiState.update { it.copy(errorMessage = formatError(err)) }
      }
    }
  }

  fun onOpenedMapsForPlace(place: Place) {
    _uiState.update { it.copy(lastNavigatedPlace = place) }
  }

  fun dismissLastNavigated() {
    _uiState.update { it.copy(lastNavigatedPlace = null) }
  }

  fun spin() {
    val state = _uiState.value
    if (state.isSpinning || state.candidates.isEmpty()) return

    viewModelScope.launch {
      val picked = withContext(Dispatchers.IO) { engine.spinWheel(state.candidates) }
      if (picked != null) {
        val index = state.candidates.indexOfFirst { it.place.id == picked.place.id }
        if (index >= 0) {
          val nextStreak = AuthPrefs.recordDailyActivity(getApplication())
          val updatedRecent = (listOf(picked.place) + state.recentSpins.filter { it.id != picked.place.id }).take(6)
          _uiState.update {
            it.copy(
              isSpinning = true,
              pickedCandidate = picked,
              pickedIndex = index,
              streakDays = nextStreak,
              recentSpins = updatedRecent,
              activeQuest = MINI_QUESTS.random(),
              spinTriggerId = it.spinTriggerId + 1,
            )
          }
        }
      }
    }
  }

  fun completeActiveQuest() {
    val quest = _uiState.value.activeQuest ?: return
    val ctx = getApplication<Application>()
    val nextXp = AuthPrefs.addQuestXp(ctx, 20)
    val nextSnacks = AuthPrefs.addPetSnacks(ctx, 1)
    _uiState.update {
      it.copy(
        activeQuest = null,
        questXp = nextXp,
        petSnacks = nextSnacks,
        questsDone = AuthPrefs.getQuestsDone(ctx),
        statusMessage = "Hoàn thành \"$quest\" (+20 XP, +1 Bánh Pet) ★",
      )
    }
  }

  fun feedPixelPet() {
    val ctx = getApplication<Application>()
    if (_uiState.value.petSnacks <= 0) {
      _uiState.update {
        it.copy(statusMessage = "Hết Bánh Pixel rồi! Hãy đi ăn hoặc làm Quest để nhận thêm nhé.")
      }
      return
    }
    val oldStage = petStageForCount(_uiState.value.petFeedCount)
    val (snacks, fed) = AuthPrefs.feedPet(ctx)
    val newStage = petStageForCount(fed)
    _uiState.update {
      it.copy(
        petSnacks = snacks,
        petFeedCount = fed,
        statusMessage = if (newStage > oldStage) {
          "Tuyệt vời! Pet đã tiến hóa lên Cấp $newStage! ★"
        } else {
          "Măm măm! Pet rất thích Bánh Pixel (+1 độ thân thiết)"
        },
      )
    }
  }

  fun cyclePetType() {
    val ctx = getApplication<Application>()
    val nextType = (_uiState.value.petType + 1) % 3
    AuthPrefs.setPetType(ctx, nextType)
    _uiState.update { it.copy(petType = nextType) }
  }

  private fun petStageForCount(fed: Int): Int = when {
    fed >= 15 -> 3
    fed >= 5 -> 2
    else -> 1
  }

  fun spinComboTour() {
    val state = _uiState.value
    val ctx = getApplication<Application>()
    viewModelScope.launch {
      val stops = withContext(Dispatchers.IO) {
        val allCandidates = engine.getWheelCandidates(
          userLat = state.userLat,
          userLng = state.userLng,
          maxRadiusKm = if (state.hasRealGps) state.maxRadiusKm else 0.0,
          category = null,
          excludedIds = state.excludedIds,
        )
        if (allCandidates.isEmpty()) return@withContext emptyList<ComboStop>()

        val foodPool = allCandidates.filter { it.place.category == PlaceCategory.FOOD }
        val drinkPool = allCandidates.filter {
          it.place.category == PlaceCategory.HANGOUT && !isPlayActivity(it.place)
        }
        val playPool = allCandidates.filter {
          it.place.category == PlaceCategory.HANGOUT && isPlayActivity(it.place)
        }

        val step1 = (foodPool.ifEmpty { allCandidates }).random()
        val step2 = pickNearbyOrRandom(
          pool = drinkPool.ifEmpty { allCandidates.filter { it.place.id != step1.place.id } },
          anchor = step1.place,
          usedIds = setOf(step1.place.id),
        )
        val used2 = setOfNotNull(step1.place.id, step2?.place?.id)
        val step3 = pickNearbyOrRandom(
          pool = playPool.ifEmpty {
            allCandidates.filter { it.place.id !in used2 && it.place.category == PlaceCategory.HANGOUT }
          }.ifEmpty { allCandidates.filter { it.place.id !in used2 } },
          anchor = (step2 ?: step1).place,
          usedIds = used2,
        )

        buildList {
          add(ComboStop("1. Ăn gì", step1))
          if (step2 != null) add(ComboStop("2. Uống gì", step2))
          if (step3 != null) add(ComboStop("3. Chơi gì", step3))
        }
      }

      if (stops.isNotEmpty()) {
        val combos = AuthPrefs.incrementComboCount(ctx)
        _uiState.update {
          it.copy(
            comboTour = stops,
            comboCount = combos,
          )
        }
      } else {
        _uiState.update {
          it.copy(statusMessage = "Không đủ địa điểm để tạo Combo (hãy nới lỏng bộ lọc).")
        }
      }
    }
  }

  fun rerollComboStep(stepIndex: Int) {
    val state = _uiState.value
    val currentTour = state.comboTour
    if (stepIndex !in currentTour.indices) return
    viewModelScope.launch {
      val replacement = withContext(Dispatchers.IO) {
        val allCandidates = engine.getWheelCandidates(
          userLat = state.userLat,
          userLng = state.userLng,
          maxRadiusKm = if (state.hasRealGps) state.maxRadiusKm else 0.0,
          category = null,
          excludedIds = state.excludedIds,
        )
        val otherIds = currentTour
          .filterIndexed { idx, _ -> idx != stepIndex }
          .map { it.candidate.place.id }
          .toSet()
        val targetCat = currentTour[stepIndex].candidate.place.category
        val pool = allCandidates
          .filter { it.place.id !in otherIds && it.place.category == targetCat }
          .ifEmpty { allCandidates.filter { it.place.id !in otherIds } }
        pool.randomOrNull()
      } ?: return@launch

      _uiState.update { s ->
        val updated = s.comboTour.toMutableList()
        if (stepIndex in updated.indices) {
          updated[stepIndex] = updated[stepIndex].copy(candidate = replacement)
        }
        s.copy(comboTour = updated)
      }
    }
  }

  fun clearComboTour() {
    _uiState.update { it.copy(comboTour = emptyList()) }
  }

  fun onSpinAnimationFinished() {
    _uiState.update { it.copy(isSpinning = false) }
  }

  fun rejectCurrentCandidate() {
    val current = _uiState.value.pickedCandidate ?: return
    _uiState.update {
      it.copy(
        excludedIds = it.excludedIds + current.place.id,
        pickedCandidate = null,
        pickedIndex = null,
      )
    }
    refreshData()
  }

  fun resetExclusions() {
    _uiState.update {
      it.copy(excludedIds = emptyList(), pickedCandidate = null, pickedIndex = null)
    }
    refreshData()
  }

  fun resetWheel() {
    _uiState.update {
      it.copy(
        selectedCategory = null,
        selectedTag = null,
        maxRadiusKm = 0.0,
        onlyUnvisited = false,
        excludedIds = emptyList(),
        pickedCandidate = null,
        pickedIndex = null,
        statusMessage = "Đã làm mới vòng quay về trạng thái ban đầu ✓",
      )
    }
    refreshData()
  }

  fun deletePlace(id: String) {
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) { engine.deletePlace(id) }
      }.onSuccess {
        _uiState.update { state ->
          val cleared = if (state.pickedCandidate?.place?.id == id) null else state.pickedCandidate
          state.copy(pickedCandidate = cleared)
        }
        refreshData()
      }.onFailure { err ->
        _uiState.update { it.copy(errorMessage = formatError(err)) }
      }
    }
  }

  fun signInGoogle(activityContext: Context) {
    viewModelScope.launch {
      GoogleAuthHelper.signInWithGoogle(activityContext)
        .onSuccess { user ->
          _uiState.update {
            it.copy(currentUser = user, authMessage = "Đã đăng nhập: ${user.displayName}")
          }
        }
        .onFailure { err ->
          _uiState.update { it.copy(authMessage = formatError(err)) }
        }
    }
  }

  fun uploadToGoogleCloud() {
    val user = _uiState.value.currentUser
    if (user == null) {
      _uiState.update { it.copy(authMessage = "Hãy đăng nhập Google trước khi tải lên Cloud.") }
      return
    }
    pendingDriveAction = PendingDriveAction.UPLOAD
    authorizeAndRunDrive(user.email)
  }

  fun restoreFromGoogleCloud() {
    val user = _uiState.value.currentUser
    if (user == null) {
      _uiState.update { it.copy(authMessage = "Hãy đăng nhập Google trước khi khôi phục.") }
      return
    }
    pendingDriveAction = PendingDriveAction.RESTORE
    authorizeAndRunDrive(user.email)
  }

  private fun authorizeAndRunDrive(email: String?) {
    if (_uiState.value.isCloudBusy) return
    val ctx = getApplication<Application>()
    _uiState.update { it.copy(isCloudBusy = true, authMessage = "Đang kết nối Google Drive...") }

    viewModelScope.launch {
      GoogleDriveBackup.authorizeDrive(ctx, email)
        .onSuccess { outcome ->
          when (outcome) {
            is DriveAuthOutcome.Ready -> executeDriveAction(outcome.accessToken)
            is DriveAuthOutcome.NeedsConsent -> {
              _uiState.update {
                it.copy(
                  isCloudBusy = false,
                  pendingDriveConsent = outcome.pendingIntent,
                  authMessage = "Vui lòng cấp quyền Google Drive...",
                )
              }
            }
          }
        }
        .onFailure { err ->
          _uiState.update { it.copy(isCloudBusy = false, authMessage = formatError(err)) }
        }
    }
  }

  fun onDriveConsentResult(data: Intent?) {
    _uiState.update { it.copy(pendingDriveConsent = null) }
    val ctx = getApplication<Application>()
    GoogleDriveBackup.extractAccessTokenFromResult(ctx, data)
      .onSuccess { token ->
        _uiState.update { it.copy(isCloudBusy = true) }
        viewModelScope.launch { executeDriveAction(token) }
      }
      .onFailure { err ->
        _uiState.update { it.copy(isCloudBusy = false, authMessage = formatError(err)) }
      }
  }

  fun clearDriveConsent() {
    _uiState.update { it.copy(pendingDriveConsent = null, isCloudBusy = false) }
  }

  private suspend fun executeDriveAction(accessToken: String) {
    when (pendingDriveAction) {
      PendingDriveAction.UPLOAD -> {
        val result = runCatching {
          val places = withContext(Dispatchers.IO) { engine.listPlaces(null) }
          GoogleDriveBackup.uploadPlaces(accessToken, places).getOrThrow()
        }
        result.onSuccess { count ->
          _uiState.update {
            it.copy(
              isCloudBusy = false,
              authMessage = "Đã tải $count quán lên Google Drive Cloud ✓",
            )
          }
        }.onFailure { err ->
          _uiState.update { it.copy(isCloudBusy = false, authMessage = formatError(err)) }
        }
      }

      PendingDriveAction.RESTORE -> {
        val result = runCatching {
          GoogleDriveBackup.restorePlaces(accessToken, engine).getOrThrow()
        }
        result.onSuccess { count ->
          _uiState.update {
            it.copy(
              isCloudBusy = false,
              authMessage = "Đã khôi phục $count quán từ Google Drive Cloud ✓",
            )
          }
          refreshData()
          startBackgroundGeocoding()
        }.onFailure { err ->
          _uiState.update { it.copy(isCloudBusy = false, authMessage = formatError(err)) }
        }
      }
    }
  }

  fun signOut() {
    val ctx = getApplication<Application>()
    viewModelScope.launch {
      GoogleAuthHelper.signOut(ctx)
      _uiState.update { it.copy(currentUser = null, authMessage = "Đã đăng xuất") }
    }
  }

  fun clearError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  private fun refreshData() {
    val state = _uiState.value
    viewModelScope.launch {
      runCatching {
        withContext(Dispatchers.IO) {
          val all = engine.listPlaces(null)
          val rawCandidates = engine.getWheelCandidates(
            userLat = state.userLat,
            userLng = state.userLng,
            maxRadiusKm = if (state.hasRealGps) state.maxRadiusKm else 0.0,
            category = state.selectedCategory,
            excludedIds = state.excludedIds,
          )
          val byVisited = if (state.onlyUnvisited) {
            rawCandidates.filter { candidate ->
              val notes = candidate.place.notes.orEmpty()
              !notes.contains("Đã đến", ignoreCase = true)
            }
          } else {
            rawCandidates
          }
          val tagFilter = state.selectedTag
          val filtered = if (tagFilter.isNullOrBlank()) {
            byVisited
          } else {
            byVisited.filter { candidate ->
              matchesActivityTag(candidate.place, tagFilter)
            }
          }
          val tags = collectAvailableTags(all)
          val districts = computeDistrictMastery(all)
          Triple(filtered, all, Pair(tags, districts))
        }
      }.onSuccess { (candidates, all, meta) ->
        _uiState.update {
          it.copy(
            candidates = candidates,
            allPlaces = all,
            availableTags = meta.first,
            districtMastery = meta.second,
          )
        }
      }.onFailure { err ->
        _uiState.update { it.copy(errorMessage = formatError(err)) }
      }
    }
  }

  private fun pickNearbyOrRandom(
    pool: List<WheelCandidate>,
    anchor: Place,
    usedIds: Set<String>,
  ): WheelCandidate? {
    val cleanPool = pool.filter { it.place.id !in usedIds }
    if (cleanPool.isEmpty()) return null
    val hasAnchorCoords = kotlin.math.abs(anchor.latitude) > 0.001 && kotlin.math.abs(anchor.longitude) > 0.001
    if (!hasAnchorCoords) return cleanPool.random()
    val nearby = cleanPool.filter { cand ->
      val p = cand.place
      kotlin.math.abs(p.latitude) > 0.001 &&
        haversineKm(anchor.latitude, anchor.longitude, p.latitude, p.longitude) <= 3.0
    }
    return (nearby.ifEmpty { cleanPool }).random()
  }

  private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
      kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
      kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
    return 2.0 * r * kotlin.math.asin(kotlin.math.sqrt(a))
  }

  private fun isPlayActivity(place: Place): Boolean {
    val text = "${place.name} ${place.notes.orEmpty()}".lowercase()
    return PLAY_KEYWORDS.any { text.contains(it) }
  }

  private fun computeDistrictMastery(places: List<Place>): List<DistrictProgress> {
    val grouped = linkedMapOf<String, MutableList<Place>>()
    places.forEach { place ->
      val area = extractAreaName(place.address)
      grouped.getOrPut(area) { mutableListOf() }.add(place)
    }
    return grouped.entries
      .map { (area, list) ->
        val visited = list.count { it.notes.orEmpty().contains("Đã đến", ignoreCase = true) }
        DistrictProgress(
          areaName = area,
          visitedCount = visited,
          totalCount = list.size,
        )
      }
      .sortedWith(
        compareByDescending<DistrictProgress> { it.visitedCount }
          .thenByDescending { it.totalCount }
      )
      .take(12)
  }

  private fun extractAreaName(address: String): String {
    val cleaned = address.trim()
    val commaPart = cleaned.split(",").firstOrNull()?.trim().orEmpty()
    // Strip leading house numbers like "52", "101A", "12/4" to group by street/area name
    val withoutNumber = commaPart.replace(Regex("""^\d+[A-Za-z/]*\s+"""), "").trim()
    return withoutNumber.ifEmpty { commaPart }.ifEmpty { "Khác" }
  }

  private fun collectAvailableTags(places: List<Place>): List<String> {
    val tagSet = linkedSetOf<String>()
    places.forEach { place ->
      extractPlaceTags(place).forEach { tagSet.add(it) }
    }
    return tagSet.toList()
  }

  private fun matchesActivityTag(place: Place, tag: String): Boolean {
    val tags = extractPlaceTags(place)
    if (tags.any { it.equals(tag, ignoreCase = true) }) return true
    val text = "${place.name} ${place.notes.orEmpty()}".lowercase()
    return text.contains(tag.lowercase())
  }

  private fun extractPlaceTags(place: Place): List<String> {
    val notes = place.notes.orEmpty()
    val explicit = notes.split("•")
      .map { it.trim() }
      .firstOrNull { it.startsWith("Tag:", ignoreCase = true) }
      ?.substringAfter(":")
      ?.split(",", ";", "/")
      ?.map { it.trim() }
      ?.filter { it.isNotEmpty() && !it.all { ch -> ch.isDigit() || ch == '.' || ch == ',' } }
      .orEmpty()
    if (explicit.isNotEmpty()) return explicit

    val inferred = mutableListOf<String>()
    val lower = "${place.name} $notes".lowercase()
    if (PLAY_KEYWORDS.any { lower.contains(it) }) inferred.add("Đi chơi")
    if (listOf("trong nhà", "máy lạnh", "cinema", "bida", "bowling", "karaoke", "bảo tàng").any { lower.contains(it) }) {
      inferred.add("Trong nhà")
    }
    if (listOf("ngoài trời", "công viên", "bờ sông", "sân thượng", "vỉa hè").any { lower.contains(it) }) {
      inferred.add("Ngoài trời")
    }
    if (listOf("đêm", "khuya", "bar", "pub").any { lower.contains(it) }) {
      inferred.add("Tối/Đêm")
    }
    return inferred
  }

  companion object {
    private val PLAY_KEYWORDS = listOf(
      "bida", "bowling", "karaoke", "xem phim", "rạp phim", "cinema",
      "công viên", "bảo tàng", "boardgame", "board game", "gaming",
      "du lịch", "chill", "hồ bơi", "thể thao", "đi chơi", "vui chơi",
    )

    private val MINI_QUESTS = listOf(
      "📸 Chụp 1 tấm ảnh check-in tại đây",
      "🎲 Gọi 1 món/trò mới chưa từng thử",
      "📵 Cất điện thoại 20 phút để tận hưởng",
      "🗣️ Hỏi nhân viên món best-seller hôm nay",
      "⭐ Lưu lại đánh giá sau khi trải nghiệm",
    )
  }

  private fun formatError(err: Throwable): String {
    val root = generateSequence(err) { it.cause }.last()
    return "${root::class.java.simpleName}: ${root.message ?: root.toString()}"
  }
}
