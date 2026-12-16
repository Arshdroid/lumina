package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.FaceRecognitionEngine
import com.example.data.LuminaRepository
import com.example.model.EventPhoto
import com.example.model.EventVisibility
import com.example.model.NormalizedFaceBox
import com.example.model.PhotoEvent
import com.example.model.ProcessingStatus
import com.example.model.RecentEventAccess
import com.example.model.ScanMatchResult
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.util.ImageStorageUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UploadProgressState(
    val isRunning: Boolean = false,
    val total: Int = 0,
    val completed: Int = 0,
    val currentLabel: String = "",
    val lastError: String? = null
)

sealed interface FaceScanState {
    data object Idle : FaceScanState
    data object AnalyzingSelfie : FaceScanState
    data class Matching(
        val processedCount: Int,
        val totalCount: Int,
        val matchesFoundSoFar: Int
    ) : FaceScanState
    data class Completed(
        val eventId: String,
        val eventTitle: String,
        val matchedCount: Int,
        val scannedCount: Int,
        val thresholdUsed: Int
    ) : FaceScanState
    data class Error(val message: String) : FaceScanState
}

@OptIn(ExperimentalCoroutinesApi::class)
class LuminaViewModel(
    private val repository: LuminaRepository,
    private val faceEngine: FaceRecognitionEngine,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(tag: String, initial: UiState<T> = UiState.Loading): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error in $tag flow", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = initial
            )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("profile")

    val publicEventsState: StateFlow<UiState<List<PhotoEvent>>> =
        repository.observePublicEvents()
            .map { list -> list.filterNot { it.id.startsWith("evt_seed_") } }
            .toUiStateFlow("publicEvents")

    val organizerEventsState: StateFlow<UiState<List<PhotoEvent>>> =
        repository.observeOrganizerEvents(currentUserId)
            .map { list -> list.filterNot { it.id.startsWith("evt_seed_") } }
            .toUiStateFlow("organizerEvents")

    val unlockedEventsState: StateFlow<UiState<List<PhotoEvent>>> =
        repository.observeUnlockedEvents(currentUserId)
            .map { list -> list.filterNot { it.id.startsWith("evt_seed_") } }
            .toUiStateFlow("unlockedEvents")

    val recentEventsState: StateFlow<UiState<List<RecentEventAccess>>> =
        repository.observeRecentEvents(currentUserId)
            .map { list -> list.filterNot { it.eventId.startsWith("evt_seed_") } }
            .toUiStateFlow("recentEvents")

    val myMatchesState: StateFlow<UiState<List<ScanMatchResult>>> =
        repository.observeMyScanResults(currentUserId).toUiStateFlow("scanResults")

    private val _selectedEventId = MutableStateFlow<String?>(null)
    val selectedEventId: StateFlow<String?> = _selectedEventId.asStateFlow()

    val selectedEventState: StateFlow<UiState<PhotoEvent?>> =
        _selectedEventId.flatMapLatest { eventId ->
            if (eventId.isNullOrBlank()) flowOf(null) else repository.observeEvent(eventId)
        }.toUiStateFlow("selectedEvent", initial = UiState.Success(null))

    val selectedEventPhotosState: StateFlow<UiState<List<EventPhoto>>> =
        selectedEventState.flatMapLatest { eventState ->
            val event = (eventState as? UiState.Success)?.data
            if (event == null) {
                flowOf(emptyList())
            } else {
                repository.observeEventPhotos(
                    eventId = event.id,
                    organizerId = event.organizerId,
                    visibility = event.visibility
                )
            }
        }.toUiStateFlow("eventPhotos", initial = UiState.Success(emptyList()))

    private val _uploadProgress = MutableStateFlow(UploadProgressState())
    val uploadProgress: StateFlow<UploadProgressState> = _uploadProgress.asStateFlow()

    private val _faceScanState = MutableStateFlow<FaceScanState>(FaceScanState.Idle)
    val faceScanState: StateFlow<FaceScanState> = _faceScanState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _darkThemeOverride = MutableStateFlow<Boolean?>(null)
    val darkThemeOverride: StateFlow<Boolean?> = _darkThemeOverride.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, currentUserName, currentUserEmail)
            repository.cleanupLegacyDemoGalleries(currentUserId)
        }
    }

    fun selectEvent(eventId: String) {
        _selectedEventId.value = eventId
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun toggleTheme(currentlyDark: Boolean) {
        _darkThemeOverride.value = !currentlyDark
    }

    fun resetFaceScanState() {
        _faceScanState.value = FaceScanState.Idle
    }

    fun updateRole(role: UserRole) {
        viewModelScope.launch {
            repository.updateUserPreferences(role = role).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to update mode"
            }
        }
    }

    fun grantBiometricConsent(autoDeleteSelfie: Boolean) {
        viewModelScope.launch {
            repository.updateUserPreferences(
                biometricConsentGranted = true,
                autoDeleteSelfie = autoDeleteSelfie
            ).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to save privacy preference"
            }
        }
    }

    fun updatePrivacySettings(autoDeleteSelfie: Boolean, defaultThreshold: Int) {
        viewModelScope.launch {
            repository.updateUserPreferences(
                autoDeleteSelfie = autoDeleteSelfie,
                defaultThreshold = defaultThreshold
            ).onSuccess {
                _statusBanner.value = "Privacy & recognition settings saved"
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to save settings"
            }
        }
    }

    fun joinEventByCode(code: String, onEventFound: (String) -> Unit) {
        viewModelScope.launch {
            repository.lookupAndUnlockEventByCode(code)
                .onSuccess { event ->
                    _selectedEventId.value = event.id
                    _statusBanner.value = "Joined ${event.title}"
                    onEventFound(event.id)
                }
                .onFailure {
                    _statusBanner.value = it.localizedMessage ?: "Could not find event code"
                }
        }
    }

    fun createEvent(
        title: String,
        description: String,
        eventDate: String,
        location: String,
        eventCode: String,
        visibility: EventVisibility,
        albumsText: String,
        allowDownloads: Boolean,
        coverKey: String,
        onCreated: (String) -> Unit
    ) {
        if (title.isBlank()) {
            _statusBanner.value = "Please enter an event name."
            return
        }
        val albums = albumsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
        viewModelScope.launch {
            repository.createEvent(
                title = title,
                description = description,
                eventDate = eventDate,
                location = location,
                eventCode = eventCode,
                visibility = visibility,
                albums = albums,
                allowDownloads = allowDownloads,
                coverKey = coverKey,
                organizerName = currentUserName
            ).onSuccess { eventId ->
                _selectedEventId.value = eventId
                _statusBanner.value = "Event gallery created!"
                onCreated(eventId)
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to create event"
            }
        }
    }

    fun updateEventSettings(
        event: PhotoEvent,
        visibility: EventVisibility,
        allowDownloads: Boolean,
        newAlbum: String? = null
    ) {
        viewModelScope.launch {
            repository.updateEventSettings(event, visibility, allowDownloads, newAlbum)
                .onSuccess { _statusBanner.value = "Gallery permissions updated" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to update gallery" }
        }
    }

    fun deleteEvent(event: PhotoEvent, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteEvent(event)
                .onSuccess {
                    if (_selectedEventId.value == event.id) _selectedEventId.value = null
                    _statusBanner.value = "Event deleted"
                    onDeleted()
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete event" }
        }
    }

    fun uploadAndIndexPhotos(
        context: Context,
        event: PhotoEvent,
        albumName: String,
        uris: List<Uri>
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.Default) {
            _uploadProgress.value = UploadProgressState(
                isRunning = true,
                total = uris.size,
                completed = 0,
                currentLabel = "Preparing ${uris.size} photos..."
            )
            var indexedCount = 0
            for ((index, uri) in uris.withIndex()) {
                try {
                    _uploadProgress.value = _uploadProgress.value.copy(
                        currentLabel = "Detecting faces in photo ${index + 1} of ${uris.size}..."
                    )
                    val stored = ImageStorageUtils.saveLocalAndCompressUri(context, uri)
                        ?: continue
                    val (thumbBitmap, thumbBase64, localFileName) = stored
                    val createdId = repository.createPhotoRecord(
                        event = event,
                        albumName = albumName,
                        caption = "$albumName #${index + 1}",
                        drawableKey = "",
                        thumbnailBase64 = thumbBase64,
                        localFileName = localFileName
                    ).getOrThrow()

                    val mlKitResult = faceEngine.detectFacesOnDevice(thumbBitmap)
                    val boxesString = mlKitResult.normalizedBoxes.joinToString(";") { it.toCompactString() }

                    val aiIndex = try {
                        faceEngine.indexPhotoWithAi(thumbBitmap, mlKitResult.faceCount)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "AI scene tagging fallback for $createdId: ${e.message}")
                        null
                    }

                    repository.completePhotoIndexing(
                        eventId = event.id,
                        photoId = createdId,
                        status = ProcessingStatus.INDEXED,
                        faceCount = mlKitResult.faceCount,
                        faceBoxesSummary = boxesString,
                        aiSceneTags = aiIndex?.sceneTags ?: listOf(albumName.lowercase(), "event"),
                        aiFaceSummary = aiIndex?.faceSummary
                            ?: "${mlKitResult.faceCount} human face(s) detected and indexed.",
                        incrementEventCounters = true
                    )
                    indexedCount++
                    _uploadProgress.value = _uploadProgress.value.copy(
                        completed = index + 1
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Photo upload/index failed at index $index", e)
                    _uploadProgress.value = _uploadProgress.value.copy(
                        lastError = e.localizedMessage ?: "Upload failed"
                    )
                }
            }
            _uploadProgress.value = UploadProgressState(
                isRunning = false,
                total = uris.size,
                completed = uris.size,
                currentLabel = "Indexed $indexedCount photos"
            )
            _statusBanner.value = "Uploaded & indexed $indexedCount photo(s)"
        }
    }

    fun deletePhoto(event: PhotoEvent, photo: EventPhoto) {
        viewModelScope.launch {
            repository.deletePhoto(event, photo)
                .onSuccess { _statusBanner.value = "Photo removed from gallery" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete photo" }
        }
    }

    fun runFaceMatchScan(
        context: Context,
        event: PhotoEvent,
        selfieBitmap: Bitmap,
        thresholdPercent: Int,
        autoDeleteSelfie: Boolean
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            _faceScanState.value = FaceScanState.AnalyzingSelfie
            try {
                val selfieAnalysis = faceEngine.detectFacesOnDevice(selfieBitmap)
                if (selfieAnalysis.faceCount == 0) {
                    _faceScanState.value = FaceScanState.Error(
                        "No face was detected in your selfie. Please center your face in bright lighting and retry."
                    )
                    return@launch
                }

                val photos = repository.getEventPhotosOnce(event).getOrThrow()
                if (photos.isEmpty()) {
                    _faceScanState.value = FaceScanState.Error(
                        "This gallery has no indexed photographs yet."
                    )
                    return@launch
                }

                val discoveredMatches = mutableListOf<ScanMatchResult>()
                _faceScanState.value = FaceScanState.Matching(0, photos.size, 0)

                for ((index, photo) in photos.withIndex()) {
                    val photoBitmap = ImageStorageUtils.loadBitmapFromSource(
                        context = context,
                        drawableKey = photo.drawableKey,
                        thumbnailBase64 = photo.thumbnailBase64,
                        localFileName = photo.localFileName
                    )
                    if (photoBitmap != null) {
                        val boxes = if (photo.faceBoxesSummary.isNotBlank()) {
                            NormalizedFaceBox.parseList(photo.faceBoxesSummary)
                        } else {
                            faceEngine.detectFacesOnDevice(photoBitmap).normalizedBoxes
                        }
                        val eval = faceEngine.matchSelfieAgainstPhoto(
                            selfieBitmap = selfieBitmap,
                            eventPhotoBitmap = photoBitmap,
                            detectedBoxes = boxes
                        )
                        if (eval.isPersonPresent || eval.confidence >= 45) {
                            val matchResult = ScanMatchResult(
                                userId = currentUserId,
                                eventId = event.id,
                                eventTitle = event.title,
                                photoId = photo.id,
                                albumName = photo.albumName,
                                drawableKey = photo.drawableKey,
                                thumbnailBase64 = photo.thumbnailBase64,
                                confidence = eval.confidence.toLong(),
                                matchReason = eval.reason,
                                matchedFaceBox = eval.matchedFaceBox,
                                favorited = false
                            )
                            if (eval.confidence >= thresholdPercent) {
                                discoveredMatches.add(matchResult)
                            }
                        }
                    }
                    _faceScanState.value = FaceScanState.Matching(
                        processedCount = index + 1,
                        totalCount = photos.size,
                        matchesFoundSoFar = discoveredMatches.size
                    )
                }

                repository.saveScanMatchResults(event, discoveredMatches)
                if (autoDeleteSelfie) {
                    ImageStorageUtils.deleteLocalCachedFiles(context)
                }
                _faceScanState.value = FaceScanState.Completed(
                    eventId = event.id,
                    eventTitle = event.title,
                    matchedCount = discoveredMatches.size,
                    scannedCount = photos.size,
                    thresholdUsed = thresholdPercent
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Facial recognition scan failed", e)
                val raw = e.localizedMessage.orEmpty()
                val friendly = if (raw.contains("app check", ignoreCase = true) || raw.contains("403")) {
                    "App verification failed ($raw). Ensure Google Play Services and automatic date/time are enabled, and update to the latest APK."
                } else {
                    raw.ifBlank { "Facial matching failed. Check network connection and try again." }
                }
                _faceScanState.value = FaceScanState.Error(friendly)
            }
        }
    }

    fun toggleFavoriteMatch(match: ScanMatchResult) {
        viewModelScope.launch {
            repository.toggleFavoriteMatch(match).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not update favorite"
            }
        }
    }

    fun deleteAllMyFaceData(context: Context) {
        viewModelScope.launch {
            ImageStorageUtils.deleteLocalCachedFiles(context)
            repository.deleteAllMyFaceData()
                .onSuccess {
                    _faceScanState.value = FaceScanState.Idle
                    _statusBanner.value = "All your saved face scans and match records have been deleted."
                }
                .onFailure {
                    _statusBanner.value = it.localizedMessage ?: "Failed to delete face data"
                }
        }
    }

    private companion object {
        const val TAG = "LuminaViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
