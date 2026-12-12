package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val wireValue: String, val label: String) {
    VISITOR("visitor", "Visitor"),
    PHOTOGRAPHER("photographer", "Photographer");

    companion object {
        fun fromWire(raw: String?): UserRole =
            entries.firstOrNull { it.wireValue == raw } ?: VISITOR
    }
}

enum class EventVisibility(val wireValue: String, val label: String, val subtitle: String) {
    PUBLIC("public", "Public", "Visible to everyone in Discover"),
    INVITE_ONLY("invite_only", "Invite Only", "Accessible via QR code or event code"),
    PRIVATE("private", "Private", "Visible only to you & approved guests");

    companion object {
        fun fromWire(raw: String?): EventVisibility =
            entries.firstOrNull { it.wireValue == raw } ?: PUBLIC
    }
}

enum class ProcessingStatus(val wireValue: String, val label: String) {
    QUEUED("queued", "Queued"),
    PROCESSING("processing", "Indexing Faces"),
    INDEXED("indexed", "Indexed"),
    FAILED("failed", "Retry Needed");

    companion object {
        fun fromWire(raw: String?): ProcessingStatus =
            entries.firstOrNull { it.wireValue == raw } ?: QUEUED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = UserRole.VISITOR.wireValue,
    val biometricConsentGranted: Boolean = false,
    val autoDeleteSelfie: Boolean = true,
    val defaultThreshold: Long = 65L,
    @ServerTimestampFieldMarker val createdAt: Timestamp? = null,
    @ServerTimestampFieldMarker val updatedAt: Timestamp? = null
) {
    val userRole: UserRole get() = UserRole.fromWire(role)
}

@Keep
@IgnoreExtraProperties
data class PhotoEvent(
    @DocumentId val id: String = "",
    val organizerId: String = "",
    val organizerName: String = "",
    val title: String = "",
    val description: String = "",
    val eventDate: String = "",
    val location: String = "",
    val eventCode: String = "",
    val visibility: String = EventVisibility.PUBLIC.wireValue,
    val coverKey: String = "",
    val albums: List<String> = emptyList(),
    val photoCount: Long = 0L,
    val facesDetectedCount: Long = 0L,
    val matchRequestsCount: Long = 0L,
    val allowDownloads: Boolean = true,
    val allowedUids: List<String> = emptyList(),
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null
) {
    val visibilityMode: EventVisibility get() = EventVisibility.fromWire(visibility)

    fun toCreateMap(): Map<String, Any> {
        val raw = mapOf(
            "organizerId" to organizerId,
            "organizerName" to organizerName.take(80).ifBlank { "Organizer" },
            "title" to title.take(100),
            "description" to description.take(500).takeIf { it.isNotBlank() },
            "eventDate" to eventDate.take(40),
            "location" to location.take(120).takeIf { it.isNotBlank() },
            "eventCode" to eventCode.uppercase().take(16),
            "visibility" to visibility,
            "coverKey" to coverKey.take(120).takeIf { it.isNotBlank() },
            "albums" to albums.take(20),
            "photoCount" to photoCount.coerceAtLeast(0L),
            "facesDetectedCount" to facesDetectedCount.coerceAtLeast(0L),
            "matchRequestsCount" to matchRequestsCount.coerceAtLeast(0L),
            "allowDownloads" to allowDownloads,
            "allowedUids" to allowedUids.take(50),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class EventPhoto(
    @DocumentId val id: String = "",
    val eventId: String = "",
    val organizerId: String = "",
    val visibility: String = EventVisibility.PUBLIC.wireValue,
    val allowedUids: List<String> = emptyList(),
    val albumName: String = "Highlights",
    val caption: String = "",
    val drawableKey: String = "",
    val thumbnailBase64: String = "",
    val localFileName: String = "",
    val processingStatus: String = ProcessingStatus.QUEUED.wireValue,
    val faceCount: Long = 0L,
    val faceBoxesSummary: String = "",
    val aiSceneTags: List<String> = emptyList(),
    val aiFaceSummary: String = "",
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null
) {
    val status: ProcessingStatus get() = ProcessingStatus.fromWire(processingStatus)

    fun toCreateMap(): Map<String, Any> {
        val raw = mapOf(
            "eventId" to eventId,
            "organizerId" to organizerId,
            "visibility" to visibility,
            "allowedUids" to allowedUids.take(50),
            "albumName" to albumName.take(50).ifBlank { "Highlights" },
            "caption" to caption.take(150).takeIf { it.isNotBlank() },
            "drawableKey" to drawableKey.take(80).takeIf { it.isNotBlank() },
            "thumbnailBase64" to thumbnailBase64.take(250000).takeIf { it.isNotBlank() },
            "localFileName" to localFileName.take(150).takeIf { it.isNotBlank() },
            "processingStatus" to processingStatus,
            "faceCount" to faceCount.coerceIn(0L, 50L),
            "faceBoxesSummary" to faceBoxesSummary.take(1000).takeIf { it.isNotBlank() },
            "aiSceneTags" to aiSceneTags.take(10),
            "aiFaceSummary" to aiFaceSummary.take(600).takeIf { it.isNotBlank() },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class ScanMatchResult(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventId: String = "",
    val eventTitle: String = "",
    val photoId: String = "",
    val albumName: String = "",
    val drawableKey: String = "",
    val thumbnailBase64: String = "",
    val confidence: Long = 0L,
    val matchReason: String = "",
    val matchedFaceBox: String = "",
    val favorited: Boolean = false,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val raw = mapOf(
            "userId" to userId,
            "eventId" to eventId,
            "eventTitle" to eventTitle.take(100),
            "photoId" to photoId,
            "albumName" to albumName.take(50).ifBlank { "Highlights" },
            "drawableKey" to drawableKey.take(80).takeIf { it.isNotBlank() },
            "thumbnailBase64" to thumbnailBase64.take(250000).takeIf { it.isNotBlank() },
            "confidence" to confidence.coerceIn(0L, 100L),
            "matchReason" to matchReason.take(240).takeIf { it.isNotBlank() },
            "matchedFaceBox" to matchedFaceBox.take(80).takeIf { it.isNotBlank() },
            "favorited" to favorited,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class RecentEventAccess(
    @DocumentId val id: String = "",
    val userId: String = "",
    val eventId: String = "",
    val eventTitle: String = "",
    val eventCode: String = "",
    val eventDate: String = "",
    val coverKey: String = "",
    val matchedCount: Long = 0L,
    @com.google.firebase.firestore.ServerTimestamp val createdAt: Timestamp? = null,
    @com.google.firebase.firestore.ServerTimestamp val updatedAt: Timestamp? = null
)

private typealias ServerTimestampFieldMarker = com.google.firebase.firestore.ServerTimestamp

data class NormalizedFaceBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    fun toCompactString(): String =
        String.format(java.util.Locale.US, "%.3f,%.3f,%.3f,%.3f", left, top, right, bottom)

    companion object {
        fun parse(raw: String): NormalizedFaceBox? {
            val parts = raw.split(",")
            if (parts.size != 4) return null
            val l = parts[0].toFloatOrNull() ?: return null
            val t = parts[1].toFloatOrNull() ?: return null
            val r = parts[2].toFloatOrNull() ?: return null
            val b = parts[3].toFloatOrNull() ?: return null
            return NormalizedFaceBox(l, t, r, b)
        }

        fun parseList(raw: String): List<NormalizedFaceBox> =
            raw.split(";").mapNotNull { parse(it.trim()) }
    }
}
