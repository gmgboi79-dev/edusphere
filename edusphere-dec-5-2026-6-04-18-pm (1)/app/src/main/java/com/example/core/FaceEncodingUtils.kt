package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.tasks.await
import kotlin.math.abs
import kotlin.math.hypot

data class ExtractedFaceResult(
    val encoding: String,
    val previewBitmap: Bitmap,
    val qualityScore: Int
)

data class FaceQualityAssessment(
    val isAcceptable: Boolean,
    val qualityScore: Int,
    val rejectionReason: String? = null
)

/**
 * Shared ML Kit facial landmark geometry extractor, quality analyzer, & multi-angle matcher
 * used for 5-photo Student Registration and live Attendance Recognition.
 */
object FaceEncodingUtils {

    fun assessFaceQuality(
        face: Face,
        frameWidth: Int,
        frameHeight: Int,
        forRegistrationAngle: Boolean = false
    ): FaceQualityAssessment {
        val box = face.boundingBox
        val minWidthPx = if (frameWidth > 0) maxOf(48, (frameWidth * 0.12f).toInt()) else 48
        val minHeightPx = if (frameHeight > 0) maxOf(48, (frameHeight * 0.12f).toInt()) else 48
        if (box.width() < minWidthPx || box.height() < minHeightPx) {
            return FaceQualityAssessment(
                isAcceptable = false,
                qualityScore = 25,
                rejectionReason = "Face is too small or far away. Move closer so the face fills the frame."
            )
        }

        val maxYaw = if (forRegistrationAngle) 32f else 22f
        val maxRoll = if (forRegistrationAngle) 25f else 20f
        if (abs(face.headEulerAngleY) > maxYaw || abs(face.headEulerAngleZ) > maxRoll) {
            return FaceQualityAssessment(
                isAcceptable = false,
                qualityScore = 40,
                rejectionReason = "Face is turned too sharply (${face.headEulerAngleY.toInt()} deg). Keep head within frame."
            )
        }

        val leftEyeProb = face.leftEyeOpenProbability
        val rightEyeProb = face.rightEyeOpenProbability
        if (leftEyeProb != null && rightEyeProb != null && (leftEyeProb < 0.25f || rightEyeProb < 0.25f)) {
            return FaceQualityAssessment(
                isAcceptable = false,
                qualityScore = 48,
                rejectionReason = "Eyes appear closed or obstructed. Keep both eyes clearly open."
            )
        }

        val hasCoreLandmarks = face.getLandmark(FaceLandmark.LEFT_EYE) != null &&
            face.getLandmark(FaceLandmark.RIGHT_EYE) != null &&
            face.getLandmark(FaceLandmark.NOSE_BASE) != null

        if (!hasCoreLandmarks) {
            return FaceQualityAssessment(
                isAcceptable = false,
                qualityScore = 52,
                rejectionReason = "Poor lighting or occluded landmarks. Ensure even front lighting."
            )
        }

        val alignmentBonus = ((maxYaw - abs(face.headEulerAngleY)) / maxYaw * 20f).toInt().coerceIn(0, 20)
        val sizeRatio = if (frameWidth > 0) (box.width().toFloat() / frameWidth.toFloat()).coerceIn(0.12f, 0.65f) else 0.35f
        val sizeScore = ((sizeRatio / 0.45f) * 20f).toInt().coerceIn(6, 20)
        val finalScore = (60 + alignmentBonus + sizeScore).coerceIn(65, 99)

        return FaceQualityAssessment(
            isAcceptable = true,
            qualityScore = finalScore,
            rejectionReason = null
        )
    }

    fun computeFaceSignature(face: Face): String {
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
        val mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position
        val leftCheek = face.getLandmark(FaceLandmark.LEFT_CHEEK)?.position
        val rightCheek = face.getLandmark(FaceLandmark.RIGHT_CHEEK)?.position

        if (leftEye == null || rightEye == null || nose == null) {
            val ratio = face.boundingBox.width().toFloat() /
                face.boundingBox.height().coerceAtLeast(1).toFloat()
            return "%.4f,0.5000,0.5000,0.7200,1.0000".format(ratio)
        }

        val eyeDist = hypot(
            (rightEye.x - leftEye.x).toDouble(),
            (rightEye.y - leftEye.y).toDouble()
        ).coerceAtLeast(1.0)
        val leftEyeNose = hypot((nose.x - leftEye.x).toDouble(), (nose.y - leftEye.y).toDouble()) / eyeDist
        val rightEyeNose = hypot((nose.x - rightEye.x).toDouble(), (nose.y - rightEye.y).toDouble()) / eyeDist
        val mouthRatio = if (mouthLeft != null && mouthRight != null) {
            hypot((mouthRight.x - mouthLeft.x).toDouble(), (mouthRight.y - mouthLeft.y).toDouble()) / eyeDist
        } else {
            0.72
        }
        val cheekRatio = if (leftCheek != null && rightCheek != null) {
            hypot((rightCheek.x - leftCheek.x).toDouble(), (rightCheek.y - leftCheek.y).toDouble()) / eyeDist
        } else {
            1.45
        }
        val boxAspect = face.boundingBox.width().toDouble() / face.boundingBox.height().coerceAtLeast(1).toDouble()

        return "%.4f,%.4f,%.4f,%.4f,%.4f".format(
            leftEyeNose,
            rightEyeNose,
            mouthRatio,
            cheekRatio,
            boxAspect
        )
    }

    fun compareSignature(enrolled: String?, live: String): Double {
        if (enrolled.isNullOrBlank()) return 0.0
        val a = enrolled.split(",").mapNotNull { it.toDoubleOrNull() }
        val b = live.split(",").mapNotNull { it.toDoubleOrNull() }
        if (a.size < 3 || b.size < 3) return 0.0
        val dims = minOf(a.size, b.size)
        var sumDiff = 0.0
        for (i in 0 until dims) {
            sumDiff += abs(a[i] - b[i])
        }
        val meanDiff = sumDiff / dims.toDouble()
        return (1.0 - meanDiff * 0.45).coerceIn(0.40, 0.99)
    }

    fun bestMatchScore(encodings: List<String>, liveSignature: String): Double {
        if (encodings.isEmpty()) return 0.0
        return encodings.maxOf { compareSignature(it, liveSignature) }
    }

    fun isMatchAboveThreshold(score: Double, threshold: Double): Boolean {
        return score >= threshold.coerceIn(0.50, 0.99)
    }

    fun buildFaceMetadata(captureMode: String, qualityScores: List<Int>): String {
        val avg = if (qualityScores.isEmpty()) 90 else qualityScores.average().toInt()
        return "$captureMode|5_ANGLES|avgQuality=${avg}%".take(200)
    }

    suspend fun extractEncodingFromPhotoUri(
        context: Context,
        uri: Uri
    ): Result<ExtractedFaceResult> {
        val bitmap = ImageUtils.loadScaledBitmap(context, uri, maxDimension = 768)
            ?: return Result.failure(IllegalArgumentException("Unable to decode selected image."))
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        val detector = FaceDetection.getClient(options)
        return try {
            val faces = detector.process(InputImage.fromBitmap(bitmap, 0)).await()
            val primaryFace = faces.firstOrNull()
                ?: return Result.failure(IllegalArgumentException("No face detected in photo. Choose a clear portrait photo."))
            val quality = assessFaceQuality(
                face = primaryFace,
                frameWidth = bitmap.width,
                frameHeight = bitmap.height,
                forRegistrationAngle = true
            )
            if (!quality.isAcceptable) {
                return Result.failure(
                    IllegalArgumentException(quality.rejectionReason ?: "Selected photo failed face quality check.")
                )
            }
            Result.success(
                ExtractedFaceResult(
                    encoding = computeFaceSignature(primaryFace),
                    previewBitmap = bitmap,
                    qualityScore = quality.qualityScore
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            detector.close()
        }
    }
}
