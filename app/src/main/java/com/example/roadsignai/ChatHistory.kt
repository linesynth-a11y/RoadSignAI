package com.example.roadsignai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val chatType: String,          // "offline" или "online"
    val sender: String,            // "user" или "bot"
    val text: String = "",
    val imagePath: String? = null,
    val detectionsJson: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ChatMessageDao {
    @Insert
    suspend fun insert(msg: ChatMessageEntity)

    @Query("SELECT * FROM chat_messages WHERE chatType = :type ORDER BY timestamp ASC, id ASC")
    fun getMessages(type: String): Flow<List<ChatMessageEntity>>

    @Query("DELETE FROM chat_messages WHERE chatType = :type")
    suspend fun clearChat(type: String)
}

// --- Сериализация рамок Detection в JSON ---

fun detectionsToJson(list: List<Detection>): String {
    val arr = JSONArray()
    list.forEach { d ->
        arr.put(JSONObject().apply {
            put("classId", d.classId)
            put("label", d.label)
            put("score", d.score.toDouble())
            put("left", d.box.left.toDouble())
            put("top", d.box.top.toDouble())
            put("right", d.box.right.toDouble())
            put("bottom", d.box.bottom.toDouble())
        })
    }
    return arr.toString()
}

fun detectionsFromJson(json: String?): List<Detection> {
    if (json.isNullOrBlank()) return emptyList()
    return try {
        val arr = JSONArray(json)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Detection(
                classId = o.getInt("classId"),
                label = o.getString("label"),
                score = o.getDouble("score").toFloat(),
                box = RectF(
                    o.getDouble("left").toFloat(),
                    o.getDouble("top").toFloat(),
                    o.getDouble("right").toFloat(),
                    o.getDouble("bottom").toFloat()
                )
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

// --- Сохранение и загрузка фото для офлайн-чата ---

fun saveBitmapToInternal(context: Context, bitmap: Bitmap): String? {
    return try {
        val dir = File(context.filesDir, "chat_photos").apply { mkdirs() }
        val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        }
        file.absolutePath
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

fun loadBitmapFromPath(path: String?): Bitmap? {
    if (path.isNullOrBlank()) return null
    val file = File(path)
    if (!file.exists()) return null
    return BitmapFactory.decodeFile(file.absolutePath)
}