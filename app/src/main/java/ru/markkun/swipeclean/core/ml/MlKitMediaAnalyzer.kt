package ru.markkun.swipeclean.core.ml

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class MlKitMediaAnalyzer(
    private val contentResolver: ContentResolver,
) : MediaMlAnalyzer {

    private val faceDetectorDelegate = lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.12f)
            .build()
        FaceDetection.getClient(options)
    }

    private val textRecognizerDelegate = lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val imageLabelerDelegate = lazy {
        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.65f)
            .build()
        ImageLabeling.getClient(options)
    }

    private val faceDetector: FaceDetector
        get() = faceDetectorDelegate.value

    private val textRecognizer: TextRecognizer
        get() = textRecognizerDelegate.value

    private val imageLabeler: ImageLabeler
        get() = imageLabelerDelegate.value

    override suspend fun analyze(uri: Uri): MlAnalysisResult? {
        val bitmap = ThumbnailLoader.loadThumbnail(contentResolver, uri, MAX_THUMBNAIL_DIMENSION_PX)
            ?: return null

        return try {
            analyzeBitmap(bitmap)
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    suspend fun analyzeBitmap(bitmap: Bitmap): MlAnalysisResult? {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)

            val faces = faceDetector.process(inputImage).await()
            if (faces.isNotEmpty()) {
                return MlAnalysisResult(
                    hasFace = true,
                    textCharCount = 0,
                    textBlockCount = 0,
                    labels = emptyList(),
                    isDocumentLike = false,
                )
            }

            val recognizedText = textRecognizer.process(inputImage).await()
            val textBlockCount = recognizedText.textBlocks.size
            val textCharCount = StudyTextHeuristics.countNonWhitespaceChars(recognizedText.text)

            val labels = imageLabeler.process(inputImage).await().map { label ->
                MlImageLabel(
                    text = label.text,
                    confidence = label.confidence,
                )
            }

            val isDocumentLike = StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = textBlockCount,
                textCharCount = textCharCount,
                labels = labels,
            )

            MlAnalysisResult(
                hasFace = false,
                textCharCount = textCharCount,
                textBlockCount = textBlockCount,
                labels = labels,
                isDocumentLike = isDocumentLike,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override fun close() {
        if (faceDetectorDelegate.isInitialized()) {
            runCatching { faceDetector.close() }
        }
        if (textRecognizerDelegate.isInitialized()) {
            runCatching { textRecognizer.close() }
        }
        if (imageLabelerDelegate.isInitialized()) {
            runCatching { imageLabeler.close() }
        }
    }

    private companion object {
        const val MAX_THUMBNAIL_DIMENSION_PX = 512
    }
}
