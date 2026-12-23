package dev.omakasekim.ferrite.platform

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.omakasekim.ferrite.audio.BoardSound
import dev.omakasekim.ferrite.audio.SoundSynth
import dev.omakasekim.ferrite.core.LatLng
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

class AndroidHost(private val activity: ComponentActivity) : Host {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tracks = HashMap<BoardSound, AudioTrack>()
    private var permissionResult: CompletableDeferred<Boolean>? = null

    private val permissionLauncher = activity.registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionResult?.complete(result.values.any { it } || hasLocationPermission())
        permissionResult = null
    }

    override val store: KeyValueStore = object : KeyValueStore {
        private val prefs = activity.getSharedPreferences("ferrite", Context.MODE_PRIVATE)
        override fun getString(key: String): String? = prefs.getString(key, null)
        override fun putString(key: String, value: String?) {
            prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
        }
    }

    init {
        // Rendering takes a moment, so it happens ahead of the first sound.
        scope.launch { BoardSound.entries.forEach { track(it) } }
    }

    @Synchronized
    private fun track(sound: BoardSound): AudioTrack = tracks.getOrPut(sound) {
        val samples = SoundSynth.render(sound)
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SoundSynth.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
            .also { it.write(samples, 0, samples.size) }
    }

    /** Media sounds ignore the ringer switch, so the app checks it: a phone set to silent or vibrate stays quiet. */
    private fun silenced(): Boolean =
        (activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode != AudioManager.RINGER_MODE_NORMAL

    override fun play(sound: BoardSound) {
        if (silenced()) return
        scope.launch {
            val track = track(sound)
            runCatching {
                track.stop()
                track.reloadStaticData()
                track.play()
            }
        }
    }

    override fun alert() {
        play(BoardSound.APPROACH)
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                (activity.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                activity.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 250, 500, 250, 800), -1))
        } catch (_: RuntimeException) {
            // No motor, or the system refused. The sound and the words on screen are still there.
        }
    }

    override fun reduceMotion(): Boolean =
        Settings.Global.getFloat(activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    override fun screenReaderOn(): Boolean =
        (activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager).isTouchExplorationEnabled

    override fun stopSounds() {
        scope.launch {
            synchronized(this@AndroidHost) { tracks.values.toList() }.forEach { runCatching { it.pause(); it.flush() } }
        }
    }

    override fun keepScreenOn(on: Boolean) {
        activity.runOnUiThread {
            if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun setFullScreen(on: Boolean) {
        activity.runOnUiThread {
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            if (on) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    override fun holdLandscape(on: Boolean) {
        activity.runOnUiThread {
            activity.requestedOrientation =
                if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
    }

    override fun locationAllowed(): Boolean = hasLocationPermission()

    private fun hasLocationPermission(): Boolean =
        activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            activity.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): LatLng? {
        if (!hasLocationPermission()) {
            // Two screens can ask at once. They share one question and one answer, or the first would wait forever.
            val waiting = permissionResult ?: CompletableDeferred<Boolean>().also {
                permissionResult = it
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
            if (!waiting.await()) return null
        }
        val manager = activity.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        // GPS comes last: it seldom answers indoors, and a platform is indoors.
        val providers = listOfNotNull(
            if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
        )
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val cached = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
        fun Location.ageMs() = (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000
        if (cached != null && cached.ageMs() < FRESH_LOCATION_MS) return cached.toLatLng()
        // An old position is no longer where someone is, and showing it as "here" would send them the wrong way.
        val recent = cached?.takeIf { it.ageMs() < OLDEST_LOCATION_MS }
        var live: Location? = null
        for (provider in providers) {
            live = ask(manager, provider)
            if (live != null) break
        }
        return (live ?: recent)?.toLatLng()
    }

    @SuppressLint("MissingPermission")
    private suspend fun ask(manager: LocationManager, provider: String): Location? = withTimeoutOrNull(6_000) {
        suspendCancellableCoroutine<Location?> { continuation ->
            // A provider can be switched off, or need the precise permission, between the check and the call.
            runCatching {
                if (Build.VERSION.SDK_INT >= 30) {
                    manager.getCurrentLocation(provider, null, activity.mainExecutor) { location ->
                        if (continuation.isActive) continuation.resume(location)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    manager.requestSingleUpdate(provider, { location -> if (continuation.isActive) continuation.resume(location) }, activity.mainLooper)
                }
            }.onFailure { if (continuation.isActive) continuation.resume(null) }
        }
    }

    private fun Location.toLatLng() = LatLng(latitude, longitude)

    override fun share(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        activity.startActivity(Intent.createChooser(intent, null))
    }

    override fun openUrl(url: String) {
        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    fun release() {
        scope.cancel()
        synchronized(this) {
            tracks.values.forEach { runCatching { it.release() } }
            tracks.clear()
        }
    }

    private companion object {
        const val FRESH_LOCATION_MS = 120_000L
        const val OLDEST_LOCATION_MS = 600_000L
    }
}
