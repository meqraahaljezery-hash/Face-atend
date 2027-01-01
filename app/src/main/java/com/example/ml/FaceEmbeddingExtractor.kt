package com.example.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.util.Log
import androidx.camera.core.ImageProxy
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

sealed interface EmbeddingResult {
    data class Success(val embedding: FloatArray) : EmbeddingResult
    data object ModelMissing : EmbeddingResult
    data class Error(val message: String) : EmbeddingResult
}

/**
 * محرك استخراج متجهات الوجه محلياً باستخدام نموذج MobileFaceNet (LiteRT / TensorFlow Lite).
 *
 * - مسار النموذج داخل المشروع: app/src/main/assets/mobilefacenet.tflite
 * - أبعاد المدخل: [1, 112, 112, 3] Float32 (RGB)
 * - التطبيع: (pixel - 127.5f) / 128.0f
 * - أبعاد المخرج: [1, 192] Float32 مُطبّع بمعيار L2
 * - عتبة التشابه الجيبي الافتراضية (Cosine Similarity): 0.55f (قابلة للتعديل من الإعدادات)
 */
class FaceEmbeddingExtractor(context: Context) : AutoCloseable {

    private var interpreter: Interpreter? = null
    private val lock = Any()

    val isModelAvailable: Boolean
        get() = interpreter != null

    var loadError: String? = null
        private set

    init {
        loadModelSafely(context.applicationContext)
    }

    private fun loadModelSafely(context: Context) {
        try {
            val modelBuffer = loadMappedModel(context, MODEL_FILE_NAME)
            val options = Interpreter.Options().apply {
                setNumThreads(4)
            }
            interpreter = Interpreter(modelBuffer, options)
            loadError = null
        } catch (e: Exception) {
            interpreter = null
            loadError = e.message
            Log.w(TAG, "MobileFaceNet model not found or could not be loaded: ${e.message}")
        }
    }

    private fun loadMappedModel(context: Context, fileName: String): MappedByteBuffer {
        val afd = context.assets.openFd(fileName)
        FileInputStream(afd.fileDescriptor).use { inputStream ->
            val fileChannel = inputStream.channel
            return fileChannel.map(
                FileChannel.MapMode.READ_ONLY,
                afd.startOffset,
                afd.declaredLength
            )
        }
    }

    /**
     * يستخرج متجه الوجه (192 بُعداً) من صورة وجه مقصوصة.
     */
    fun extractEmbedding(faceBitmap: Bitmap): EmbeddingResult {
        val tflite = interpreter ?: return EmbeddingResult.ModelMissing
        return try {
            val resized = if (faceBitmap.width == INPUT_SIZE && faceBitmap.height == INPUT_SIZE) {
                faceBitmap
            } else {
                Bitmap.createScaledBitmap(faceBitmap, INPUT_SIZE, INPUT_SIZE, true)
            }
            val inputBuffer = convertBitmapToByteBuffer(resized)
            if (resized !== faceBitmap) {
                resized.recycle()
            }

            val output = Array(1) { FloatArray(EMBEDDING_DIMENSION) }
            synchronized(lock) {
                tflite.run(inputBuffer, output)
            }
            val normalized = l2Normalize(output[0])
            EmbeddingResult.Success(normalized)
        } catch (e: Exception) {
            Log.e(TAG, "Error running MobileFaceNet inference", e)
            EmbeddingResult.Error(e.message ?: "Unknown inference error")
        }
    }

    private fun convertBitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val byteBuffer = ByteBuffer.allocateDirect(1 * INPUT_SIZE * INPUT_SIZE * 3 * Float.SIZE_BYTES)
        byteBuffer.order(ByteOrder.nativeOrder())

        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        var pixelIndex = 0
        for (y in 0 until INPUT_SIZE) {
            for (x in 0 until INPUT_SIZE) {
                val pixel = pixels[pixelIndex++]
                val r = ((pixel shr 16) and 0xFF)
                val g = ((pixel shr 8) and 0xFF)
                val b = (pixel and 0xFF)
                byteBuffer.putFloat((r - IMAGE_MEAN) / IMAGE_STD)
                byteBuffer.putFloat((g - IMAGE_MEAN) / IMAGE_STD)
                byteBuffer.putFloat((b - IMAGE_MEAN) / IMAGE_STD)
            }
        }
        byteBuffer.rewind()
        return byteBuffer
    }

    override fun close() {
        synchronized(lock) {
            interpreter?.close()
            interpreter = null
        }
    }

    companion object {
        private const val TAG = "FaceEmbeddingExtractor"
        const val MODEL_FILE_NAME = "mobilefacenet.tflite"
        const val INPUT_SIZE = 112
        const val EMBEDDING_DIMENSION = 192
        const val COSINE_SIMILARITY_THRESHOLD = 0.55f
        private const val IMAGE_MEAN = 127.5f
        private const val IMAGE_STD = 128.0f

        /**
         * يطبّع متجه الوجه بمعيار L2 لضمان دقة حساب التشابه الجيبي.
         */
        fun l2Normalize(vector: FloatArray): FloatArray {
            var sumSq = 0.0
            for (v in vector) {
                sumSq += (v * v).toDouble()
            }
            val norm = sqrt(sumSq).toFloat()
            if (norm <= 1e-6f) return vector.copyOf()
            return FloatArray(vector.size) { i -> vector[i] / norm }
        }

        /**
         * يحسب التشابه الجيبي (Cosine Similarity) بين متجهين للوجه.
         * القيمة تكون بين -1 و 1، وتُعدّ مطابقة عندما تتجاوز العتبة المحددة (افتراضياً 0.55).
         */
        fun cosineSimilarity(vecA: FloatArray, vecB: FloatArray): Float {
            if (vecA.size != vecB.size || vecA.isEmpty()) return 0f
            var dot = 0.0
            var normA = 0.0
            var normB = 0.0
            for (i in vecA.indices) {
                val a = vecA[i].toDouble()
                val b = vecB[i].toDouble()
                dot += a * b
                normA += a * a
                normB += b * b
            }
            val denominator = sqrt(normA) * sqrt(normB)
            if (denominator <= 1e-9) return 0f
            return (dot / denominator).toFloat()
        }

        /**
         * يقص منطقة الوجه من الصورة الأصلية مع هامش إضافي مريح.
         */
        fun cropFaceBitmap(
            source: Bitmap,
            boundingBox: Rect,
            paddingRatio: Float = 0.14f
        ): Bitmap? {
            if (source.width <= 0 || source.height <= 0) return null
            val padX = (boundingBox.width() * paddingRatio).toInt()
            val padY = (boundingBox.height() * paddingRatio).toInt()

            val left = max(0, boundingBox.left - padX)
            val top = max(0, boundingBox.top - padY)
            val right = min(source.width, boundingBox.right + padX)
            val bottom = min(source.height, boundingBox.bottom + padY)

            val width = right - left
            val height = bottom - top
            if (width <= 16 || height <= 16) return null

            return Bitmap.createBitmap(source, left, top, width, height)
        }

        /**
         * يحوّل إطار CameraX ImageProxy إلى Bitmap بالاتجاه الصحيح،
         * مع دعم عكس الصورة عند استخدام الكاميرا الأمامية.
         */
        fun imageProxyToUprightBitmap(
            imageProxy: ImageProxy,
            mirrorHorizontally: Boolean
        ): Bitmap {
            val rawBitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
            if (rotation == 0f && !mirrorHorizontally) {
                return rawBitmap
            }
            val matrix = Matrix().apply {
                if (rotation != 0f) {
                    postRotate(rotation)
                }
                if (mirrorHorizontally) {
                    postScale(-1f, 1f)
                }
            }
            val transformed = Bitmap.createBitmap(
                rawBitmap,
                0,
                0,
                rawBitmap.width,
                rawBitmap.height,
                matrix,
                true
            )
            if (transformed !== rawBitmap) {
                rawBitmap.recycle()
            }
            return transformed
        }
    }
}
