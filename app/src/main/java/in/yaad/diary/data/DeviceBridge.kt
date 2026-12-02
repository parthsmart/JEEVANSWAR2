package `in`.yaad.diary.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.core.content.ContextCompat
import `in`.yaad.diary.MainActivity
import `in`.yaad.diary.model.AppLang
import java.util.Locale

class DeviceBridge(private val context: Context) {
    companion object {
        const val CHANNEL_ID = "dose-reminders"
    }

    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    private var onSpeakingChanged: ((Boolean) -> Unit)? = null

    init {
        ensureNotificationChannel()
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    onSpeakingChanged?.invoke(true)
                }

                override fun onDone(utteranceId: String?) {
                    onSpeakingChanged?.invoke(false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onSpeakingChanged?.invoke(false)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    onSpeakingChanged?.invoke(false)
                }
            })
        }
    }

    fun setSpeakingListener(listener: (Boolean) -> Unit) {
        onSpeakingChanged = listener
    }

    fun speak(text: String, lang: AppLang) {
        val engine = tts ?: return
        if (!ttsReady || text.isBlank()) return
        engine.stop()
        val locale = Locale.forLanguageTag(lang.localeTag)
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.forLanguageTag("en-IN"))
        }
        engine.setSpeechRate(0.9f)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "yaad-${System.currentTimeMillis()}")
    }

    fun silence() {
        tts?.stop()
        onSpeakingChanged?.invoke(false)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    private fun ensureNotificationChannel() {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Medicine reminders",
            NotificationManager.IMPORTANCE_HIGH,
        )
        nm.createNotificationChannel(channel)
    }

    fun notificationsEnabled(): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return nm.areNotificationsEnabled()
    }

    fun postNotification(title: String, body: String, tag: String) {
        if (!notificationsEnabled()) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(tag.hashCode(), notification)
    }

    fun dialPhone(phone: String) {
        val clean = phone.trim()
        if (!Regex("^[+]?[0-9]{3,15}$").matches(clean)) return
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchSafely(intent)
    }

    fun openWhatsApp(phone: String, message: String = "") {
        val clean = phone.replace(Regex("[^0-9]"), "")
        if (clean.isEmpty()) return
        val url = buildString {
            append("https://wa.me/")
            append(clean)
            if (message.isNotBlank()) {
                append("?text=")
                append(Uri.encode(message))
            }
        }
        openHttpsUrl(url)
    }

    fun openHttpsUrl(rawUrl: String) {
        val uri = Uri.parse(rawUrl.trim())
        if (uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null) return
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchSafely(intent)
    }

    private fun launchSafely(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app available to open this action.", Toast.LENGTH_SHORT).show()
        }
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun fetchCurrentLocation(onResult: (String?) -> Unit) {
        if (!hasLocationPermission()) {
            onResult(null)
            return
        }
        val lm = context.getSystemService(LocationManager::class.java)
        if (lm == null) {
            onResult(null)
            return
        }
        val provider = when {
            lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) && Build.VERSION.SDK_INT >= 31 -> LocationManager.FUSED_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider == null) {
            val last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            onResult(last?.let { "https://www.google.com/maps?q=${it.latitude},${it.longitude}" })
            return
        }
        val handler = Handler(Looper.getMainLooper())
        var completed = false
        fun finish(loc: Location?) {
            if (completed) return
            completed = true
            onResult(loc?.let { "https://www.google.com/maps?q=${it.latitude},${it.longitude}" })
        }
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                val cancel = CancellationSignal()
                lm.getCurrentLocation(provider, cancel, context.mainExecutor) { loc ->
                    finish(loc)
                }
                handler.postDelayed({
                    cancel.cancel()
                    finish(null)
                }, 10_000L)
            } else {
                @Suppress("DEPRECATION")
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        lm.removeUpdates(this)
                        finish(location)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(p: String?, status: Int, extras: Bundle?) {}
                }
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                handler.postDelayed({
                    lm.removeUpdates(listener)
                    finish(null)
                }, 10_000L)
            }
        } catch (_: Exception) {
            finish(null)
        }
    }
}
