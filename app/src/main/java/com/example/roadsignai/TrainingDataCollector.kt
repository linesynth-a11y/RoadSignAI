package com.example.roadsignai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import java.io.File
import java.io.FileOutputStream

object TrainingDataCollector {
    fun saveCrop(context: Context, source: Bitmap, box: RectF): String {
        val dir = File(context.filesDir, "training_samples")
        if (!dir.exists()) dir.mkdirs()

        val left = box.left.toInt().coerceIn(0, source.width - 1)
        val top = box.top.toInt().coerceIn(0, source.height - 1)
        val right = box.right.toInt().coerceIn(left + 1, source.width)
        val bottom = box.bottom.toInt().coerceIn(top + 1, source.height)
        val crop = Bitmap.createBitmap(source, left, top, right - left, bottom - top)

        val file = File(dir, "sample_${System.currentTimeMillis()}_${(0..999999).random()}.jpg")
        FileOutputStream(file).use { output ->
            crop.compress(Bitmap.CompressFormat.JPEG, 92, output)
        }
        if (crop !== source) crop.recycle()
        return file.absolutePath
    }
}
