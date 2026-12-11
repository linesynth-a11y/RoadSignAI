package com.example.roadsignai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.CompatibilityList
import org.tensorflow.lite.gpu.GpuDelegateFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class Detection(
    val classId: Int,
    val label: String,
    val score: Float,
    val box: RectF
)

class TrafficSignDetector(
    context: Context,
    modelName: String = "signs.tflite",
    labelsName: String = "labels.txt"
) {
    private val interpreter: Interpreter
    val labelsEn: List<String>
    val labelsRu: List<String>

    val inputWidth: Int
    val inputHeight: Int

    private val inW: Int
    private val inH: Int
    private val isNCHW: Boolean
    private val inputBuffer: ByteBuffer
    private val outputBuffer: ByteBuffer
    private val pixels: IntArray
    private val letterbox: Bitmap
    private val lbCanvas: Canvas
    private val outShape: IntArray
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var closed = false

    init {
        val bytes = context.assets.open(modelName).use { it.readBytes() }
        val modelBuf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        modelBuf.put(bytes)
        modelBuf.rewind()

        val options = Interpreter.Options().apply {
            setNumThreads(4)
            try {
                val compatList = CompatibilityList()
                if (compatList.isDelegateSupportedOnThisDevice) {
                    val gpuOptions = GpuDelegateFactory.Options().apply {
                        setSerializationParams("roadsign_model_v1", context.cacheDir.absolutePath)
                    }
                    addDelegateFactory(GpuDelegateFactory(gpuOptions))
                    Log.d("SignDetector", "Используется GPU")
                }
            } catch (e: Exception) {
                Log.e("SignDetector", "Ошибка GPU, используем CPU", e)
            }
        }
        interpreter = Interpreter(modelBuf, options)

        labelsEn = context.assets.open(labelsName).bufferedReader().readLines().filter { it.isNotBlank() }
        labelsRu = try {
            val ru = context.assets.open("labels_ru.txt").bufferedReader().readLines().filter { it.isNotBlank() }
            if (ru.size == labelsEn.size) ru else labelsEn
        } catch (e: Exception) { labelsEn }

        val inShape = interpreter.getInputTensor(0).shape()
        if (inShape.size == 4 && inShape[1] == 3) {
            isNCHW = true
            inH = inShape[2]
            inW = inShape[3]
        } else if (inShape.size == 4) {
            isNCHW = false
            inH = inShape[1]
            inW = inShape[2]
        } else {
            isNCHW = false
            inH = 640
            inW = 640
        }
        inputWidth = inW
        inputHeight = inH

        outShape = interpreter.getOutputTensor(0).shape()
        val total = outShape[1] * outShape[2]
        outputBuffer = ByteBuffer.allocateDirect(total * 4).order(ByteOrder.nativeOrder())
        inputBuffer = ByteBuffer.allocateDirect(4 * inW * inH * 3).order(ByteOrder.nativeOrder())
        pixels = IntArray(inW * inH)
        letterbox = Bitmap.createBitmap(inW, inH, Bitmap.Config.ARGB_8888)
        lbCanvas = Canvas(letterbox)

        Log.d("SignDetector", "Вход: ${inShape.toList()} (${if (isNCHW) "NCHW" else "NHWC"})")
        Log.d("SignDetector", "Выход: ${outShape.toList()}")
    }

    @Synchronized
    fun detect(src: Bitmap, confThreshold: Float = 0.4f, iouThreshold: Float = 0.5f): List<Detection> {
        if (closed) return emptyList()

        val sameSize = src.width == inW && src.height == inH
        val scale: Float
        val padX: Float
        val padY: Float

        if (sameSize) {
            scale = 1f; padX = 0f; padY = 0f
            src.getPixels(pixels, 0, inW, 0, 0, inW, inH)
        } else {
            scale = minOf(inW.toFloat() / src.width, inH.toFloat() / src.height)
            val newW = src.width * scale
            val newH = src.height * scale
            padX = (inW - newW) / 2f
            padY = (inH - newH) / 2f
            lbCanvas.drawColor(Color.rgb(114, 114, 114))
            lbCanvas.drawBitmap(src, null, RectF(padX, padY, padX + newW, padY + newH), paint)
            letterbox.getPixels(pixels, 0, inW, 0, 0, inW, inH)
        }

        inputBuffer.rewind()
        if (isNCHW) {
            for (p in pixels) inputBuffer.putFloat(((p shr 16) and 0xFF) / 255f)
            for (p in pixels) inputBuffer.putFloat(((p shr 8) and 0xFF) / 255f)
            for (p in pixels) inputBuffer.putFloat((p and 0xFF) / 255f)
        } else {
            for (p in pixels) {
                inputBuffer.putFloat(((p shr 16) and 0xFF) / 255f)
                inputBuffer.putFloat(((p shr 8) and 0xFF) / 255f)
                inputBuffer.putFloat((p and 0xFF) / 255f)
            }
        }
        inputBuffer.rewind()

        outputBuffer.rewind()
        interpreter.run(inputBuffer, outputBuffer)

        return postprocess(src.width, src.height, scale, padX, padY, confThreshold, iouThreshold)
    }

    private fun postprocess(
        srcW: Int, srcH: Int, scale: Float, padX: Float, padY: Float,
        confThreshold: Float, iouThreshold: Float
    ): List<Detection> {
        val a = outShape[1]
        val b = outShape[2]
        val channelsFirst = a < b
        val numBoxes = if (channelsFirst) b else a
        val numCh = if (channelsFirst) a else b
        val numClasses = numCh - 4

        fun v(c: Int, i: Int): Float {
            val idx = if (channelsFirst) c * numBoxes + i else i * numCh + c
            return outputBuffer.getFloat(idx * 4)
        }

        val raw = ArrayList<FloatArray>()
        var maxCoord = 0f
        for (i in 0 until numBoxes) {
            var best = -1
            var bestScore = 0f
            for (c in 0 until numClasses) {
                val s = v(4 + c, i)
                if (s > bestScore) { bestScore = s; best = c }
            }
            if (best < 0 || bestScore < confThreshold) continue
            val cx = v(0, i); val cy = v(1, i); val w = v(2, i); val h = v(3, i)
            maxCoord = maxOf(maxCoord, cx, cy, w, h)
            raw.add(floatArrayOf(cx, cy, w, h, bestScore, best.toFloat()))
        }

        val sx = if (maxCoord <= 1.5f) inW.toFloat() else 1f
        val sy = if (maxCoord <= 1.5f) inH.toFloat() else 1f

        val candidates = raw.map { r ->
            val cx = r[0] * sx; val cy = r[1] * sy
            val w = r[2] * sx; val h = r[3] * sy
            val x1 = ((cx - w / 2 - padX) / scale).coerceIn(0f, srcW.toFloat())
            val y1 = ((cy - h / 2 - padY) / scale).coerceIn(0f, srcH.toFloat())
            val x2 = ((cx + w / 2 - padX) / scale).coerceIn(0f, srcW.toFloat())
            val y2 = ((cy + h / 2 - padY) / scale).coerceIn(0f, srcH.toFloat())
            val id = r[5].toInt()
            Detection(id, labelsEn.getOrElse(id) { "class $id" }, r[4], RectF(x1, y1, x2, y2))
        }

        val sorted = candidates.sortedByDescending { it.score }
        val kept = ArrayList<Detection>()
        for (d in sorted) {
            if (kept.none { iou(it.box, d.box) > iouThreshold }) kept.add(d)
        }
        return kept
    }

    private fun iou(a: RectF, b: RectF): Float {
        val l = maxOf(a.left, b.left); val t = maxOf(a.top, b.top)
        val r = minOf(a.right, b.right); val btm = minOf(a.bottom, b.bottom)
        val inter = maxOf(0f, r - l) * maxOf(0f, btm - t)
        val union = a.width() * a.height() + b.width() * b.height() - inter
        return if (union <= 0f) 0f else inter / union
    }

    @Synchronized
    fun close() {
        closed = true
        interpreter.close()
    }
}