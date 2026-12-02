package `in`.yaad.diary.data

import android.content.Context
import `in`.yaad.diary.model.DiaryDb
import `in`.yaad.diary.model.DiaryEngine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class DiaryRepository(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val storageFile: File
        get() = File(context.filesDir, "yaad_diary_v1.json")

    private val prefs
        get() = context.getSharedPreferences("yaad_prefs", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): DiaryDb {
        val file = storageFile
        if (file.exists()) {
            try {
                val raw = file.readText()
                if (raw.isNotBlank()) {
                    return json.decodeFromString<DiaryDb>(raw)
                }
            } catch (_: Exception) {
                // Fall through to re-seed if file is corrupted
            }
        }
        val seeded = DiaryEngine.seed()
        save(seeded)
        return seeded
    }

    @Synchronized
    fun save(db: DiaryDb): Boolean {
        return try {
            val tmp = File(context.filesDir, "yaad_diary_v1.json.tmp")
            tmp.writeText(json.encodeToString(db))
            tmp.renameTo(storageFile)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getGeminiEndpoint(): String =
        prefs.getString("endpoint", "").orEmpty()

    fun setGeminiEndpoint(url: String) {
        prefs.edit().putString("endpoint", url.trim()).apply()
    }
}
