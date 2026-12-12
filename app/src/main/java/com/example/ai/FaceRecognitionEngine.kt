package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.NormalizedFaceBox
import com.example.util.ImageStorageUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class DetectedFacesAnalysis(
    val faceCount: Int,
    val normalizedBoxes: List<NormalizedFaceBox>,
    val qualityHint: String
)

data class AiPhotoIndexResult(
    val sceneTags: List<String>,
    val faceSummary: String
)

data class FaceMatchEvaluation(
    val isPersonPresent: Boolean,
    val confidence: Int,
    val matchedFaceBox: String,
    val reason: String
)

class FaceRecognitionEngine {

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.05f)
            .build()
        FaceDetection.getClient(options)
    }

    private val indexSchema = Schema.obj(
        properties = mapOf(
            "sceneTags" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 concise lowercase tags describing the event scene"
            ),
            "faceSummary" to Schema.string(
                description = "Concise visual summary of the people and lighting in the photo without identifying names"
            )
        )
    )

    private val matchSchema = Schema.obj(
        properties = mapOf(
            "isPersonPresent" to Schema.boolean(
                description = "True if the person in the selfie appears in the event photograph"
            ),
            "confidence" to Schema.integer(
                description = "Match confidence score from 0 to 100 based on facial structure, eyes, nose, jawline, hair, and overall likeness"
            ),
            "matchedFaceBox" to Schema.string(
                description = "Normalized left,top,right,bottom box (0.0 to 1.0) of the matching face in the event photo, or empty string if none"
            ),
            "reason" to Schema.string(
                description = "Brief explanation of matching facial traits or why there is no match"
            )
        )
    )

    private fun indexConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = indexSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun matchConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = matchSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryIndexModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = indexConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackIndexModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = indexConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = matchConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = matchConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun detectFacesOnDevice(bitmap: Bitmap): DetectedFacesAnalysis {
        val image = InputImage.fromBitmap(bitmap, 0)
        val faces: List<Face> = faceDetector.process(image).await()
        val w = bitmap.width.coerceAtLeast(1).toFloat()
        val h = bitmap.height.coerceAtLeast(1).toFloat()
        val boxes = faces.map { face ->
            val r = face.boundingBox
            NormalizedFaceBox(
                left = (r.left / w).coerceIn(0f, 1f),
                top = (r.top / h).coerceIn(0f, 1f),
                right = (r.right / w).coerceIn(0f, 1f),
                bottom = (r.bottom / h).coerceIn(0f, 1f)
            )
        }
        val hint = when {
            faces.isEmpty() -> "No clear face detected. Try facing brighter light."
            faces.size > 1 -> "${faces.size} faces in frame. Center only your face."
            else -> {
                val f = faces.first()
                when {
                    kotlin.math.abs(f.headEulerAngleY) > 24f -> "Turn slightly toward the lens."
                    f.boundingBox.width() < bitmap.width * 0.18f -> "Move closer to the circle guide."
                    else -> "Face aligned! Ready to scan."
                }
            }
        }
        return DetectedFacesAnalysis(
            faceCount = faces.size,
            normalizedBoxes = boxes,
            qualityHint = hint
        )
    }

    suspend fun indexPhotoWithAi(
        bitmap: Bitmap,
        detectedFaceCount: Int
    ): AiPhotoIndexResult {
        val scaled = ImageStorageUtils.scaleBitmap(bitmap, 768)
        val prompt = content {
            image(scaled)
            text(
                "Analyze this event photograph (on-device detector found $detectedFaceCount faces). " +
                    "Return concise scene tags and a brief description of the people, outfits, expressions, and lighting."
            )
        }
        val jsonString = runWithFallback(primaryIndexModel, fallbackIndexModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        val json = JSONObject(jsonString)
        val tagsArr = json.optJSONArray("sceneTags")
        val tags = buildList {
            if (tagsArr != null) {
                for (i in 0 until tagsArr.length()) {
                    val t = tagsArr.optString(i).trim()
                    if (t.isNotBlank()) add(t)
                }
            }
        }.take(6)
        val summary = json.optString("faceSummary", "Event photograph indexed for facial matching.").take(500)
        return AiPhotoIndexResult(sceneTags = tags, faceSummary = summary)
    }

    suspend fun matchSelfieAgainstPhoto(
        selfieBitmap: Bitmap,
        eventPhotoBitmap: Bitmap,
        detectedBoxes: List<NormalizedFaceBox>
    ): FaceMatchEvaluation {
        val scaledSelfie = ImageStorageUtils.scaleBitmap(selfieBitmap, 512)
        val scaledPhoto = ImageStorageUtils.scaleBitmap(eventPhotoBitmap, 896)
        val boxContext = if (detectedBoxes.isEmpty()) {
            "Check all visible faces in the event photograph."
        } else {
            "Detected face bounding boxes (left,top,right,bottom 0..1): " +
                detectedBoxes.joinToString("; ") { it.toCompactString() }
        }

        val prompt = content {
            text("Image 1 is the visitor's reference selfie:")
            image(scaledSelfie)
            text("Image 2 is an event photograph:")
            image(scaledPhoto)
            text(
                "Carefully determine whether the person in Image 1 (selfie) appears anywhere in Image 2 (event photograph). " +
                    "Account for different lighting, angles, expressions, glasses, or partial side views, while avoiding false positives on different people. " +
                    "$boxContext Return confidence 0..100, isPersonPresent, the closest matchedFaceBox from Image 2 (or empty string), and a concise reason."
            )
        }

        val jsonString = runWithFallback(primaryMatchModel, fallbackMatchModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        val json = JSONObject(jsonString)
        val present = json.optBoolean("isPersonPresent", false)
        val confidence = json.optInt("confidence", 0).coerceIn(0, 100)
        val box = json.optString("matchedFaceBox", "").take(75)
        val reason = json.optString("reason", "Evaluated facial landmarks and appearance.").take(220)
        return FaceMatchEvaluation(
            isPersonPresent = present,
            confidence = confidence,
            matchedFaceBox = box,
            reason = reason
        )
    }

    private companion object {
        const val TAG = "FaceRecognitionEngine"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
