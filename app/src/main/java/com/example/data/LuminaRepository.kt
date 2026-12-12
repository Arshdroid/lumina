package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.EventPhoto
import com.example.model.EventVisibility
import com.example.model.PhotoEvent
import com.example.model.ProcessingStatus
import com.example.model.RecentEventAccess
import com.example.model.ScanMatchResult
import com.example.model.UserProfile
import com.example.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LuminaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Cross-user observation blocked" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleStreamError(it, OperationType.GET, path, uid) }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String, email: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Lumina Guest" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email.trim().take(120),
                    "role" to UserRole.VISITOR.wireValue,
                    "biometricConsentGranted" to false,
                    "autoDeleteSelfie" to true,
                    "defaultThreshold" to 65L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        role: UserRole? = null,
        biometricConsentGranted: Boolean? = null,
        autoDeleteSelfie: Boolean? = null,
        defaultThreshold: Int? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            role?.let { updates["role"] = it.wireValue }
            biometricConsentGranted?.let { updates["biometricConsentGranted"] = it }
            autoDeleteSelfie?.let { updates["autoDeleteSelfie"] = it }
            defaultThreshold?.let { updates["defaultThreshold"] = it.coerceIn(40, 95).toLong() }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observePublicEvents(): Flow<List<PhotoEvent>> = flow {
        val uid = requireUserId()
        val path = "events"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", EventVisibility.PUBLIC.wireValue)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PhotoEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeOrganizerEvents(organizerId: String): Flow<List<PhotoEvent>> = flow {
        val uid = requireUserId()
        check(uid == organizerId)
        val path = "events"
        emitAll(
            db.collection(path)
                .whereEqualTo("organizerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PhotoEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeUnlockedEvents(userId: String): Flow<List<PhotoEvent>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "events"
        emitAll(
            db.collection(path)
                .whereArrayContains("allowedUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PhotoEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeRecentEvents(userId: String): Flow<List<RecentEventAccess>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/recent_events"
        emitAll(
            db.collection("users").document(uid).collection("recent_events")
                .snapshots()
                .map { snap ->
                    snap.toObjects(RecentEventAccess::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, OperationType.LIST, path, uid) }
        )
    }

    fun observeEvent(eventId: String): Flow<PhotoEvent?> = flow {
        val uid = requireUserId()
        val path = "events/$eventId"
        emitAll(
            db.collection("events").document(eventId)
                .snapshots()
                .map { it.toObject(PhotoEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { handleStreamError(it, OperationType.GET, path, uid) }
        )
    }

    fun observeEventPhotos(
        eventId: String,
        organizerId: String,
        visibility: String
    ): Flow<List<EventPhoto>> = flow {
        val uid = requireUserId()
        val path = "events/$eventId/photos"
        val collectionRef = db.collection("events").document(eventId).collection("photos")
        // Query MUST align 1:1 with firestore.rules allow list branches
        val alignedQuery = when {
            organizerId == uid -> collectionRef.whereEqualTo("organizerId", uid)
            visibility == EventVisibility.PUBLIC.wireValue ->
                collectionRef.whereEqualTo("visibility", EventVisibility.PUBLIC.wireValue)
            else -> collectionRef.whereArrayContains("allowedUids", uid)
        }
        emitAll(
            alignedQuery
                .snapshots()
                .map { snap ->
                    snap.toObjects(EventPhoto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { handleStreamError(it, OperationType.LIST, path, uid) }
        )
    }

    suspend fun getEventPhotosOnce(event: PhotoEvent): Result<List<EventPhoto>> {
        val path = "events/${event.id}/photos"
        return try {
            val uid = requireUserId()
            val collectionRef = db.collection("events").document(event.id).collection("photos")
            val alignedQuery = when {
                event.organizerId == uid -> collectionRef.whereEqualTo("organizerId", uid)
                event.visibility == EventVisibility.PUBLIC.wireValue ->
                    collectionRef.whereEqualTo("visibility", EventVisibility.PUBLIC.wireValue)
                else -> collectionRef.whereArrayContains("allowedUids", uid)
            }
            val snap = alignedQuery.get().await()
            val list = snap.toObjects(EventPhoto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeMyScanResults(userId: String): Flow<List<ScanMatchResult>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/scan_results"
        emitAll(
            db.collection("users").document(uid).collection("scan_results")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ScanMatchResult::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.confidence }
                }
                .catch { handleStreamError(it, OperationType.LIST, path, uid) }
        )
    }

    suspend fun createEvent(
        title: String,
        description: String,
        eventDate: String,
        location: String,
        eventCode: String,
        visibility: EventVisibility,
        albums: List<String>,
        allowDownloads: Boolean,
        coverKey: String,
        organizerName: String
    ): Result<String> {
        val path = "events"
        return try {
            val uid = requireUserId()
            val cleanCode = eventCode.trim().uppercase().replace(Regex("[^A-Z0-9\\-]"), "")
                .take(16)
                .let { if (it.length < 4) "LUM-${(1000..9999).random()}" else it }
            val eventRef = db.collection("events").document()
            val cleanAlbums = albums.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)
                .ifEmpty { listOf("Highlights") }
            val event = PhotoEvent(
                organizerId = uid,
                organizerName = organizerName.ifBlank { "Photographer" }.take(80),
                title = title.trim().take(100),
                description = description.trim().take(500),
                eventDate = eventDate.trim().ifBlank { "Dec 2026" }.take(40),
                location = location.trim().take(120),
                eventCode = cleanCode,
                visibility = visibility.wireValue,
                coverKey = coverKey.ifBlank { "img_event_gala" },
                albums = cleanAlbums,
                photoCount = 0L,
                facesDetectedCount = 0L,
                matchRequestsCount = 0L,
                allowDownloads = allowDownloads,
                allowedUids = listOf(uid)
            )
            val invitePayload = mapOf(
                "eventId" to eventRef.id,
                "organizerId" to uid,
                "eventTitle" to event.title,
                "visibility" to event.visibility,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            batch.set(eventRef, event.toCreateMap())
            batch.set(db.collection("event_invites").document(cleanCode), invitePayload)
            batch.commit().await()
            Result.success(eventRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateEventSettings(
        event: PhotoEvent,
        visibility: EventVisibility,
        allowDownloads: Boolean,
        newAlbumName: String? = null
    ): Result<Unit> {
        val path = "events/${event.id}"
        return try {
            val uid = requireUserId()
            check(event.organizerId == uid) { "Only the organizer can update event settings." }
            val updatedAlbums = if (!newAlbumName.isNullOrBlank()) {
                (event.albums + newAlbumName.trim()).distinct().take(20)
            } else {
                event.albums
            }
            val batch = db.batch()
            batch.update(
                db.collection("events").document(event.id),
                mapOf(
                    "visibility" to visibility.wireValue,
                    "allowDownloads" to allowDownloads,
                    "albums" to updatedAlbums,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("event_invites").document(event.eventCode),
                mapOf(
                    "visibility" to visibility.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(event: PhotoEvent): Result<Unit> {
        val path = "events/${event.id}"
        return try {
            val uid = requireUserId()
            check(event.organizerId == uid) { "Only the organizer can delete this event." }
            val photosSnap = db.collection("events").document(event.id)
                .collection("photos").whereEqualTo("organizerId", uid).get().await()
            val batch = db.batch()
            photosSnap.documents.forEach { batch.delete(it.reference) }
            batch.delete(db.collection("event_invites").document(event.eventCode))
            batch.delete(db.collection("events").document(event.id))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createPhotoRecord(
        event: PhotoEvent,
        albumName: String,
        caption: String,
        drawableKey: String,
        thumbnailBase64: String,
        localFileName: String
    ): Result<String> {
        val path = "events/${event.id}/photos"
        return try {
            val uid = requireUserId()
            val photoRef = db.collection("events").document(event.id).collection("photos").document()
            val photo = EventPhoto(
                eventId = event.id,
                organizerId = uid,
                visibility = event.visibility,
                allowedUids = event.allowedUids.ifEmpty { listOf(uid) },
                albumName = albumName.ifBlank { "Highlights" }.take(50),
                caption = caption.take(150),
                drawableKey = drawableKey,
                thumbnailBase64 = thumbnailBase64,
                localFileName = localFileName,
                processingStatus = ProcessingStatus.PROCESSING.wireValue,
                faceCount = 0L,
                aiSceneTags = emptyList(),
                aiFaceSummary = ""
            )
            photoRef.set(photo.toCreateMap()).await()
            Result.success(photoRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun completePhotoIndexing(
        eventId: String,
        photoId: String,
        status: ProcessingStatus,
        faceCount: Int,
        faceBoxesSummary: String,
        aiSceneTags: List<String>,
        aiFaceSummary: String,
        incrementEventCounters: Boolean
    ): Result<Unit> {
        val path = "events/$eventId/photos/$photoId"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val photoRef = db.collection("events").document(eventId).collection("photos").document(photoId)
            val updates = mutableMapOf<String, Any>(
                "processingStatus" to status.wireValue,
                "faceCount" to faceCount.coerceIn(0, 50).toLong(),
                "aiSceneTags" to aiSceneTags.take(10),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (faceBoxesSummary.isNotBlank()) updates["faceBoxesSummary"] = faceBoxesSummary.take(1000)
            if (aiFaceSummary.isNotBlank()) updates["aiFaceSummary"] = aiFaceSummary.take(600)
            batch.update(photoRef, updates)

            if (incrementEventCounters) {
                val eventRef = db.collection("events").document(eventId)
                batch.update(
                    eventRef,
                    mapOf(
                        "photoCount" to FieldValue.increment(1L),
                        "facesDetectedCount" to FieldValue.increment(faceCount.coerceAtLeast(0).toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Log.d("LuminaRepo", "Indexed photo $photoId ($faceCount faces) by $uid")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePhoto(event: PhotoEvent, photo: EventPhoto): Result<Unit> {
        val path = "events/${event.id}/photos/${photo.id}"
        return try {
            val uid = requireUserId()
            check(event.organizerId == uid)
            val batch = db.batch()
            batch.delete(db.collection("events").document(event.id).collection("photos").document(photo.id))
            val photoDecrement = if (photo.status == ProcessingStatus.INDEXED && event.photoCount > 0L) -1L else 0L
            val facesDecrement = -minOf(event.facesDetectedCount.coerceAtLeast(0L), photo.faceCount.coerceAtLeast(0L))
            if (photoDecrement != 0L || facesDecrement != 0L) {
                batch.update(
                    db.collection("events").document(event.id),
                    mapOf(
                        "photoCount" to FieldValue.increment(photoDecrement),
                        "facesDetectedCount" to FieldValue.increment(facesDecrement),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupAndUnlockEventByCode(rawCode: String): Result<PhotoEvent> {
        val code = rawCode.trim().uppercase().replace(Regex("[^A-Z0-9\\-]"), "")
        if (code.length < 4) return Result.failure(IllegalArgumentException("Enter a valid event code (at least 4 characters)."))
        val invitePath = "event_invites/$code"
        return try {
            val uid = requireUserId()
            val inviteSnap = db.collection("event_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(NoSuchElementException("No event found for code \"$code\"."))
            }
            val eventId = inviteSnap.getString("eventId")
                ?: return Result.failure(IllegalStateException("Invalid invite record."))
            val eventRef = db.collection("events").document(eventId)
            val eventSnap = eventRef.get().await()
            val event = eventSnap.toObject(PhotoEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(NoSuchElementException("Event no longer exists."))

            if (uid !in event.allowedUids && event.allowedUids.size < 50 && event.visibility != EventVisibility.PRIVATE.wireValue) {
                eventRef.update(
                    mapOf(
                        "allowedUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recordRecentEventAccess(event, matchedCount = 0L)
            Result.success(event)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, invitePath)
            Result.failure(e)
        }
    }

    suspend fun recordRecentEventAccess(event: PhotoEvent, matchedCount: Long): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/recent_events/${event.id}"
        return try {
            val docRef = db.collection("users").document(uid).collection("recent_events").document(event.id)
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "eventId" to event.id,
                    "eventTitle" to event.title.take(100),
                    "eventCode" to event.eventCode.take(16),
                    "eventDate" to event.eventDate.take(40),
                    "coverKey" to event.coverKey.take(120),
                    "matchedCount" to matchedCount.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "eventTitle" to event.title.take(100),
                        "eventDate" to event.eventDate.take(40),
                        "coverKey" to event.coverKey.take(120),
                        "matchedCount" to matchedCount.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveScanMatchResults(
        event: PhotoEvent,
        matches: List<ScanMatchResult>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/scan_results"
        return try {
            val existingIds = db.collection("users").document(uid)
                .collection("scan_results")
                .whereEqualTo("eventId", event.id)
                .get()
                .await()
                .documents
                .mapTo(mutableSetOf()) { it.id }

            val batch = db.batch()
            matches.forEach { match ->
                val docId = "${event.id}_${match.photoId}"
                val docRef = db.collection("users").document(uid).collection("scan_results").document(docId)
                if (docId in existingIds) {
                    val updates = mutableMapOf<String, Any>(
                        "confidence" to match.confidence.coerceIn(0L, 100L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (match.matchReason.isNotBlank()) updates["matchReason"] = match.matchReason.take(240)
                    if (match.matchedFaceBox.isNotBlank()) updates["matchedFaceBox"] = match.matchedFaceBox.take(80)
                    batch.update(docRef, updates)
                } else {
                    batch.set(docRef, match.copy(userId = uid).toCreateMap())
                }
            }
            if (event.visibility != EventVisibility.PRIVATE.wireValue || event.organizerId == uid) {
                val eventUpdates = mutableMapOf<String, Any>(
                    "matchRequestsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (uid !in event.allowedUids && event.allowedUids.size < 50) {
                    eventUpdates["allowedUids"] = FieldValue.arrayUnion(uid)
                }
                batch.update(db.collection("events").document(event.id), eventUpdates)
            }
            batch.commit().await()
            recordRecentEventAccess(event, matchedCount = matches.size.toLong())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFavoriteMatch(match: ScanMatchResult): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/scan_results/${match.id}"
        return try {
            db.collection("users").document(uid).collection("scan_results").document(match.id)
                .update(
                    mapOf(
                        "favorited" to !match.favorited,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllMyFaceData(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/scan_results"
        return try {
            val snap = db.collection("users").document(uid).collection("scan_results").get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "biometricConsentGranted" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seedSampleGalleriesIfEmpty(userId: String, organizerName: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val existing = db.collection("events")
                .whereEqualTo("visibility", EventVisibility.PUBLIC.wireValue)
                .limit(1)
                .get()
                .await()
            if (!existing.isEmpty) return Result.success(Unit)

            data class SeedSpec(
                val id: String,
                val code: String,
                val title: String,
                val desc: String,
                val date: String,
                val location: String,
                val coverKey: String,
                val albums: List<String>,
                val photoCaption: String,
                val faceCount: Long,
                val tags: List<String>,
                val faceSummary: String
            )

            val seeds = listOf(
                SeedSpec(
                    id = "evt_seed_wedding",
                    code = "LUM-2026",
                    title = "Twilight Garden Wedding",
                    desc = "Evening vows and courtyard champagne reception under warm bistro lights.",
                    date = "Dec 12, 2026",
                    location = "Meadowood Estate, Napa",
                    coverKey = "img_event_wedding",
                    albums = listOf("Ceremony", "Reception", "Portraits"),
                    photoCaption = "Champagne toast beneath the garden string lights",
                    faceCount = 6L,
                    tags = listOf("wedding", "reception", "toast", "evening"),
                    faceSummary = "Six guests smiling and raising champagne glasses at twilight."
                ),
                SeedSpec(
                    id = "evt_seed_concert",
                    code = "FEST-88",
                    title = "Midnight Indie Stage",
                    desc = "Live festival headline set with golden spotlights and front-row crowd moments.",
                    date = "Dec 08, 2026",
                    location = "Greek Theatre, Berkeley",
                    coverKey = "img_event_concert",
                    albums = listOf("Main Stage", "Crowd", "Backstage"),
                    photoCaption = "Encore under coral and amber stage spotlights",
                    faceCount = 8L,
                    tags = listOf("concert", "festival", "live music", "crowd"),
                    faceSummary = "Performers on stage and cheering attendees in the front rows."
                ),
                SeedSpec(
                    id = "evt_seed_gala",
                    code = "GALA-24",
                    title = "Modern Art Evening Gala",
                    desc = "Architectural pavilion preview night with collectors, artists, and candid portraits.",
                    date = "Nov 29, 2026",
                    location = "SFMOMA Atrium",
                    coverKey = "img_event_gala",
                    albums = listOf("Exhibition", "Cocktail Hour"),
                    photoCaption = "Gallery conversation beside bronze sculpture",
                    faceCount = 5L,
                    tags = listOf("gala", "art", "evening", "portraits"),
                    faceSummary = "Well-dressed attendees conversing and smiling in warm gallery light."
                )
            )

            val batch = db.batch()
            seeds.forEach { seed ->
                val eventRef = db.collection("events").document(seed.id)
                val event = PhotoEvent(
                    organizerId = uid,
                    organizerName = organizerName.ifBlank { "Lumina Studio" }.take(80),
                    title = seed.title,
                    description = seed.desc,
                    eventDate = seed.date,
                    location = seed.location,
                    eventCode = seed.code,
                    visibility = EventVisibility.PUBLIC.wireValue,
                    coverKey = seed.coverKey,
                    albums = seed.albums,
                    photoCount = 1L,
                    facesDetectedCount = seed.faceCount,
                    matchRequestsCount = 0L,
                    allowDownloads = true,
                    allowedUids = listOf(uid)
                )
                batch.set(eventRef, event.toCreateMap())

                val invitePayload = mapOf(
                    "eventId" to seed.id,
                    "organizerId" to uid,
                    "eventTitle" to seed.title,
                    "visibility" to EventVisibility.PUBLIC.wireValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(db.collection("event_invites").document(seed.code), invitePayload)

                val photoRef = eventRef.collection("photos").document("seed_photo_1")
                val photo = EventPhoto(
                    eventId = seed.id,
                    organizerId = uid,
                    visibility = EventVisibility.PUBLIC.wireValue,
                    allowedUids = listOf(uid),
                    albumName = seed.albums.first(),
                    caption = seed.photoCaption,
                    drawableKey = seed.coverKey,
                    processingStatus = ProcessingStatus.INDEXED.wireValue,
                    faceCount = seed.faceCount,
                    aiSceneTags = seed.tags,
                    aiFaceSummary = seed.faceSummary
                )
                batch.set(photoRef, photo.toCreateMap())
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "events")
            Result.failure(e)
        }
    }
}
