package `in`.yaad.diary.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import `in`.yaad.diary.model.AppLang
import `in`.yaad.diary.model.DiaryEngine
import `in`.yaad.diary.model.Medicine
import `in`.yaad.diary.model.MedicineDraft
import `in`.yaad.diary.model.VoiceAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val DEMO_HASH = "50460204f05350113a930f287f9e3e456a9b427d83a81fdc51a361a1eba5c578"
private const val DEMO_BYTE_LEN = 265121L

data class LoadedPhoto(
    val bitmap: Bitmap,
    val base64Jpeg: String,
    val isDemoSample: Boolean = false,
)

class OcrAndGeminiService(private val context: Context) {

    suspend fun loadPhotoFromUri(uri: Uri): LoadedPhoto? = withContext(Dispatchers.IO) {
        try {
            if (isDemoPhoto(uri)) {
                val dummy = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                return@withContext LoadedPhoto(dummy, "", isDemoSample = true)
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 2400) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@withContext null

            val encoded = encodeJpegBase64(bmp)
            LoadedPhoto(bmp, encoded, isDemoSample = false)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun rotate90(photo: LoadedPhoto): LoadedPhoto = withContext(Dispatchers.Default) {
        val matrix = Matrix().apply { postRotate(90f) }
        val rotated = Bitmap.createBitmap(
            photo.bitmap, 0, 0, photo.bitmap.width, photo.bitmap.height, matrix, true
        )
        LoadedPhoto(rotated, encodeJpegBase64(rotated), isDemoSample = false)
    }

    private fun encodeJpegBase64(bmp: Bitmap): String {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 87, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun isDemoPhoto(uri: Uri): Boolean {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length != -1L && afd.length != DEMO_BYTE_LEN) return false
                afd.createInputStream().use { input ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buf = ByteArray(8192)
                    var count = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        count += read
                        if (count > DEMO_BYTE_LEN) return false
                        digest.update(buf, 0, read)
                    }
                    if (count != DEMO_BYTE_LEN) return false
                    val hex = digest.digest().joinToString("") { "%02x".format(it) }
                    hex == DEMO_HASH
                }
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun recognizeTextOnDevice(bitmap: Bitmap, lang: AppLang): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        val useDevanagari = lang == AppLang.HI || lang == AppLang.MR
        val recognizer = if (useDevanagari) {
            TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        } else {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result.text.trim())
                    }
                    .addOnFailureListener { ex ->
                        if (cont.isActive) cont.resumeWithException(ex)
                    }
            }
        } finally {
            recognizer.close()
        }
    }

    private suspend fun postGemini(endpoint: String, body: JSONObject): JSONObject? =
        withContext(Dispatchers.IO) {
            if (endpoint.isBlank() || !endpoint.startsWith("https://")) return@withContext null
            var conn: HttpURLConnection? = null
            try {
                val url = URL(endpoint)
                conn = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 7000
                    readTimeout = 45000
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode != 200) return@withContext null
                val response = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                JSONObject(response)
            } catch (_: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun extractWithGemini(
        endpoint: String,
        lang: AppLang,
        text: String,
        photoBase64: String?,
        date: String,
    ): List<MedicineDraft>? {
        val payload = JSONObject().apply {
            put("task", "extract")
            put("lang", lang.label)
            put("text", text)
            if (!photoBase64.isNullOrBlank()) {
                put("image", JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", photoBase64)
                })
            }
        }
        val res = postGemini(endpoint, payload) ?: return null
        val arr = res.optJSONArray("medicines") ?: return null
        val drafts = mutableListOf<MedicineDraft>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty()) continue
            val timesArr = item.optJSONArray("times") ?: JSONArray()
            val times = (0 until timesArr.length())
                .mapNotNull { DiaryEngine.normalizeTime(timesArr.optString(it)) }
                .distinct()
            val food = item.optString("food").takeIf { it in listOf("before", "after", "with") }.orEmpty()
            val days = if (item.isNull("days")) "" else item.optString("days")
            val tpd = if (item.isNull("timesPerDay")) {
                if (times.isNotEmpty()) times.size.toString() else ""
            } else item.optString("timesPerDay")
            drafts.add(
                MedicineDraft(
                    name = name,
                    dose = item.optString("dose"),
                    timesPerDay = tpd,
                    times = times,
                    food = food,
                    days = days,
                    purpose = item.optString("purpose"),
                    start = date,
                )
            )
        }
        return drafts.ifEmpty { null }
    }

    suspend fun explainWithGemini(
        endpoint: String,
        lang: AppLang,
        med: Medicine,
        times: List<String>,
    ): List<String>? {
        val payload = JSONObject().apply {
            put("task", "explain")
            put("lang", lang.label)
            put("context", JSONObject().apply {
                put("name", med.name)
                put("dose", med.dose)
                put("food", med.food)
                put("purpose", med.purpose)
                put("times", JSONArray(times))
            })
        }
        val res = postGemini(endpoint, payload) ?: return null
        val arr = res.optJSONArray("lines") ?: return null
        val lines = (0 until arr.length()).mapNotNull {
            arr.optString(it).takeIf { s -> s.isNotBlank() }
        }
        return lines.take(3).ifEmpty { null }
    }

    suspend fun parseMedicineActionsWithGemini(
        endpoint: String,
        lang: AppLang,
        text: String,
        contextRows: List<Triple<String, String, String>>, // id, name, time
    ): List<VoiceAction>? {
        val ctxArr = JSONArray()
        for ((id, name, time) in contextRows) {
            ctxArr.put(JSONObject().apply {
                put("id", id)
                put("name", name)
                put("time", time)
            })
        }
        val payload = JSONObject().apply {
            put("task", "actions")
            put("lang", lang.label)
            put("text", text)
            put("context", ctxArr)
        }
        val res = postGemini(endpoint, payload) ?: return null
        val arr = res.optJSONArray("actions") ?: return null
        val out = mutableListOf<VoiceAction>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val type = obj.optString("type")
            if (type in listOf("stock", "taken", "note", "snooze", "skip")) {
                out.add(
                    VoiceAction(
                        type = type,
                        medicineId = obj.optString("medicineId"),
                        time = obj.optString("time"),
                        text = obj.optString("value"),
                    )
                )
            }
        }
        return out
    }
}
