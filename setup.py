
#!/usr/bin/env python3
"""Vytvoří kompletní Android projekt 'Přepis hovoru' (Kotlin + Compose + Deepgram)
v aktuální složce. Spuštění:  python setup.py
Existující soubory se přepíšou."""

import os

FILES = {}

FILES[".gitignore"] = r'''*.iml
.gradle/
build/
local.properties
.idea/
.DS_Store
*.apk
'''

FILES[".github/workflows/build-apk.yml"] = r'''name: Build APK

on:
  push:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4

      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - uses: android-actions/setup-android@v3

      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.7'

      - name: Build debug APK
        run: gradle assembleDebug --no-daemon

      - uses: actions/upload-artifact@v4
        with:
          name: app-debug-apk
          path: app/build/outputs/apk/debug/app-debug.apk
'''

FILES["settings.gradle.kts"] = r'''pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "PrepisHovoru"
include(":app")
'''

FILES["build.gradle.kts"] = r'''plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
'''

FILES["gradle.properties"] = r'''org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
'''

FILES["app/build.gradle.kts"] = r'''plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "cz.prepis.hovoru"
    compileSdk = 34

    defaultConfig {
        applicationId = "cz.prepis.hovoru"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
'''

FILES["app/src/main/AndroidManifest.xml"] = r'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.READ_PHONE_STATE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />

    <application
        android:allowBackup="false"
        android:label="@string/app_name"
        android:theme="@style/Theme.Prepis">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".TranscriptionService"
            android:exported="false"
            android:foregroundServiceType="microphone" />

        <service
            android:name=".KeepAliveAccessibilityService"
            android:exported="true"
            android:label="@string/app_name"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service_config" />
        </service>
    </application>
</manifest>
'''

FILES["app/src/main/res/values/strings.xml"] = r'''<resources>
    <string name="app_name">Přepis hovoru</string>
    <string name="a11y_description">Pomocná služba, která drží aplikaci naživu během hovoru a může automaticky spustit přepis. Nečte obsah obrazovky.</string>
</resources>
'''

FILES["app/src/main/res/values/themes.xml"] = r'''<resources>
    <style name="Theme.Prepis" parent="@android:style/Theme.Material.NoActionBar" />
</resources>
'''

FILES["app/src/main/res/xml/accessibility_service_config.xml"] = r'''<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault"
    android:canRetrieveWindowContent="false"
    android:description="@string/a11y_description"
    android:notificationTimeout="500" />
'''

KT = "app/src/main/java/cz/prepis/hovoru/"

FILES[KT + "Prefs.kt"] = r'''package cz.prepis.hovoru

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("prepis", Context.MODE_PRIVATE)

    fun apiKey(c: Context): String = sp(c).getString("api_key", "") ?: ""
    fun setApiKey(c: Context, v: String) = sp(c).edit().putString("api_key", v.trim()).apply()

    fun keepAwake(c: Context): Boolean = sp(c).getBoolean("keep_awake", true)
    fun setKeepAwake(c: Context, v: Boolean) = sp(c).edit().putBoolean("keep_awake", v).apply()

    fun autoStart(c: Context): Boolean = sp(c).getBoolean("auto_start", false)
    fun setAutoStart(c: Context, v: Boolean) = sp(c).edit().putBoolean("auto_start", v).apply()
}
'''

FILES[KT + "TranscriptStore.kt"] = r'''package cz.prepis.hovoru

import kotlinx.coroutines.flow.MutableStateFlow

data class TranscriptSegment(val speaker: Int, val text: String)

object TranscriptStore {
    enum class Status { READY, RUNNING, ERROR }

    val status = MutableStateFlow(Status.READY)
    val finalSegments = MutableStateFlow<List<TranscriptSegment>>(emptyList())
    val interim = MutableStateFlow("")
    val interimSpeaker = MutableStateFlow(0)
    val error = MutableStateFlow("")
    val warning = MutableStateFlow("")
    val callActive = MutableStateFlow(false)

    @Volatile var autoStarted = false

    fun begin() {
        error.value = ""
        warning.value = ""
        interim.value = ""
        interimSpeaker.value = 0
        status.value = Status.RUNNING
    }

    fun appendFinal(text: String, speaker: Int) {
        finalSegments.value = finalSegments.value + TranscriptSegment(speaker, text)
    }

    fun fullPlainText(): String = finalSegments.value.joinToString("\n") { it.text }

    fun setInterim(text: String, speaker: Int) {
        interim.value = text
        interimSpeaker.value = speaker
    }

    fun clear() {
        finalSegments.value = emptyList()
        interim.value = ""
        interimSpeaker.value = 0
    }
}
'''

FILES[KT + "DeepgramClient.kt"] = r'''package cz.prepis.hovoru

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class DeepgramClient(
    private val apiKey: String,
    private val listener: Listener
) {
    interface Listener {
        fun onOpen()
        fun onTranscript(text: String, isFinal: Boolean, speakerId: Int)
        fun onError(message: String)
        fun onClosed()
    }

    companion object {
        // Když by Nova-3 pro češtinu vracela HTTP 400, zkus model=nova-2.
        const val URL = "wss://api.deepgram.com/v1/listen" +
                "?model=nova-3&language=cs&encoding=linear16&sample_rate=16000" +
                "&interim_results=true&smart_format=true&diarize=true"
    }

    private val http = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private var ws: WebSocket? = null

    fun connect() {
        val req = Request.Builder()
            .url(URL)
            .addHeader("Authorization", "Token $apiKey")
            .build()

        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                listener.onOpen()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val j = JSONObject(text)
                    if (j.optString("type") != "Results") return
                    val alt = j.optJSONObject("channel")
                        ?.optJSONArray("alternatives")
                        ?.optJSONObject(0)
                    val transcript = alt?.optString("transcript").orEmpty()
                    val isFinal = j.optBoolean("is_final")
                    val words = alt?.optJSONArray("words")
                    if (words == null || words.length() == 0) {
                        if (transcript.isNotBlank()) {
                            listener.onTranscript(transcript, isFinal, 0)
                        }
                        return
                    }

                    var currentSpeaker: Int? = null
                    val currentText = StringBuilder()
                    fun dispatchSegment() {
                        val speaker = currentSpeaker ?: return
                        if (currentText.isNotEmpty()) {
                            listener.onTranscript(currentText.toString(), isFinal, speaker)
                            currentText.setLength(0)
                        }
                    }

                    for (index in 0 until words.length()) {
                        val word = words.optJSONObject(index) ?: continue
                        val wordText = word.optString("punctuated_word")
                            .ifBlank { word.optString("word") }
                        if (wordText.isBlank()) continue

                        val speaker = word.optInt("speaker", 0)
                        if (currentSpeaker != speaker) {
                            dispatchSegment()
                            currentSpeaker = speaker
                        }
                        if (currentText.isNotEmpty()) currentText.append(' ')
                        currentText.append(wordText)
                    }
                    dispatchSegment()
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code
                val msg = when (code) {
                    401, 403 -> "Neplatný API klíč (HTTP $code)"
                    400 -> "Deepgram odmítl požadavek (HTTP 400) – zkontroluj model/jazyk"
                    null -> t.message ?: "Spojení selhalo"
                    else -> "HTTP $code"
                }
                listener.onError(msg)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                listener.onClosed()
            }
        })
    }

    fun sendAudio(buf: ByteArray, len: Int) {
        ws?.send(ByteString.of(buf, 0, len))
    }

    fun close() {
        try {
            ws?.send("{\"type\":\"CloseStream\"}")
            ws?.close(1000, null)
        } catch (_: Exception) {
        }
        ws = null
    }
}
'''

FILES[KT + "AudioCapture.kt"] = r'''package cz.prepis.hovoru

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl

class AudioCapture(
    private val onData: (ByteArray, Int) -> Unit,
    private val onSilence: () -> Unit,
    private val onSound: () -> Unit
) {
    @Volatile private var running = false
    private var record: AudioRecord? = null
    private var thread: Thread? = null
    private val effects = mutableListOf<AudioEffect>()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (min <= 0) return false
        val size = maxOf(min, 6400)

        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val r: AudioRecord? = try {
                AudioRecord(
                    src, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, size
                )
            } catch (e: Exception) {
                null
            }
            if (r == null) continue
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); continue }
            try {
                r.startRecording()
            } catch (e: Exception) {
                r.release(); continue
            }
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) { r.release(); continue }
            record = r
            break
        }
        val rec = record ?: return false

        try {
            if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(rec.audioSessionId)?.let {
                    it.setEnabled(true); effects += it
                }
            }
            if (AutomaticGainControl.isAvailable()) {
                AutomaticGainControl.create(rec.audioSessionId)?.let {
                    it.setEnabled(true); effects += it
                }
            }
        } catch (_: Exception) {
        }

        running = true
        thread = Thread({
            val buf = ByteArray(3200) // 100 ms
            var quiet = 0
            var warned = false
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == 0) continue

                var silent = true
                for (i in 0 until n) {
                    if (buf[i].toInt() != 0) { silent = false; break }
                }
                if (silent) {
                    quiet++
                    if (quiet >= 30 && !warned) { warned = true; onSilence() }
                } else {
                    quiet = 0
                    if (warned) { warned = false; onSound() }
                }
                onData(buf, n)
            }
        }, "audio-capture").also { it.start() }
        return true
    }

    fun stop() {
        running = false
        try { record?.stop() } catch (_: Exception) {}
        try { thread?.join(1000) } catch (_: InterruptedException) {}
        effects.forEach { try { it.release() } catch (_: Exception) {} }
        effects.clear()
        try { record?.release() } catch (_: Exception) {}
        record = null
        thread = null
    }
}
'''

FILES[KT + "TranscriptionService.kt"] = r'''package cz.prepis.hovoru

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

class TranscriptionService : Service() {

    companion object {
        private const val CHANNEL = "prepis"
        private const val NOTIF_ID = 42

        fun start(ctx: Context, auto: Boolean = false) {
            TranscriptStore.autoStarted = auto
            ctx.startForegroundService(Intent(ctx, TranscriptionService::class.java))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, TranscriptionService::class.java))
        }
    }

    private var client: DeepgramClient? = null
    private var capture: AudioCapture? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (client != null) return START_NOT_STICKY

        if (!enterForeground()) {
            fail("Nelze spustit službu na popředí (chybí oprávnění mikrofonu?)")
            return START_NOT_STICKY
        }
        val key = Prefs.apiKey(this)
        if (key.isBlank()) {
            fail("Chybí Deepgram API klíč – ulož ho v nastavení")
            return START_NOT_STICKY
        }

        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "prepis:ws")
            .apply { acquire(4 * 60 * 60 * 1000L) }

        TranscriptStore.begin()

        client = DeepgramClient(key, object : DeepgramClient.Listener {
            override fun onOpen() = startCapture()

            override fun onTranscript(text: String, isFinal: Boolean, speakerId: Int) {
                if (isFinal) {
                    TranscriptStore.appendFinal(text, speakerId)
                    TranscriptStore.setInterim("", 0)
                } else {
                    TranscriptStore.setInterim(text, speakerId)
                }
            }

            override fun onError(message: String) = fail(message)

            override fun onClosed() {
                if (client != null) stopSelf()
            }
        }).also { it.connect() }

        return START_NOT_STICKY
    }

    private fun startCapture() {
        val c = AudioCapture(
            onData = { buf, len -> client?.sendAudio(buf, len) },
            onSilence = {
                TranscriptStore.warning.value =
                    "Mikrofon vrací ticho – systém při hovoru zvuk blokuje. Zapni hlasitý odposlech."
            },
            onSound = { TranscriptStore.warning.value = "" }
        )
        if (!c.start()) {
            fail("Nelze spustit záznam zvuku (mikrofon je obsazen nebo zablokován)")
            return
        }
        capture = c
    }

    private fun fail(msg: String) {
        TranscriptStore.error.value = msg
        TranscriptStore.status.value = TranscriptStore.Status.ERROR
        stopSelf()
    }

    private fun enterForeground(): Boolean = try {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Přepis hovoru", NotificationManager.IMPORTANCE_LOW)
        )
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setContentTitle("Přepis běží")
            .setContentText("Zvuk z mikrofonu se posílá do Deepgramu")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        true
    } catch (e: Exception) {
        false
    }

    override fun onDestroy() {
        val c = client
        client = null
        capture?.stop()
        capture = null
        c?.close()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        if (TranscriptStore.status.value != TranscriptStore.Status.ERROR) {
            TranscriptStore.status.value = TranscriptStore.Status.READY
        }
        TranscriptStore.interim.value = ""
        TranscriptStore.interimSpeaker.value = 0
        TranscriptStore.warning.value = ""
        super.onDestroy()
    }
}
'''

FILES[KT + "CallStateMonitor.kt"] = r'''package cz.prepis.hovoru

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi

/** Hlídá stav hovoru: TelephonyCallback (Android 12+), jinak PhoneStateListener. */
class CallStateMonitor(
    private val ctx: Context,
    private val onState: (Int) -> Unit
) {
    private val tm = ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private var modern: Any? = null
    private var legacy: Any? = null

    @RequiresApi(Build.VERSION_CODES.S)
    private class Cb(val f: (Int) -> Unit) : TelephonyCallback(),
        TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) = f(state)
    }

    @Suppress("DEPRECATION")
    fun start() {
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cb = Cb(onState)
                modern = cb
                tm.registerTelephonyCallback(ctx.mainExecutor, cb)
            } else {
                val l = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) =
                        onState(state)
                }
                legacy = l
                tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE)
            }
        } catch (_: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    fun stop() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (modern as? TelephonyCallback)?.let { tm.unregisterTelephonyCallback(it) }
            } else {
                (legacy as? PhoneStateListener)?.let {
                    tm.listen(it, PhoneStateListener.LISTEN_NONE)
                }
            }
        } catch (_: Exception) {
        }
        modern = null
        legacy = null
    }
}
'''

FILES[KT + "KeepAliveAccessibilityService.kt"] = r'''package cz.prepis.hovoru

import android.accessibilityservice.AccessibilityService
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent

/**
 * Nečte obrazovku. Jen drží proces naživu a při hovoru (pokud je zapnuté
 * "Automaticky při hovoru") se pokusí spustit / zastavit přepis.
 * Start služby na pozadí může Android 12–14 odmítnout – je to best-effort.
 */
class KeepAliveAccessibilityService : AccessibilityService() {

    private var monitor: CallStateMonitor? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        monitor = CallStateMonitor(this) { state ->
            val offhook = state == TelephonyManager.CALL_STATE_OFFHOOK
            TranscriptStore.callActive.value = offhook
            val running = TranscriptStore.status.value == TranscriptStore.Status.RUNNING

            if (offhook && Prefs.autoStart(this) && !running) {
                try {
                    TranscriptionService.start(this, auto = true)
                } catch (e: Exception) {
                    TranscriptStore.error.value =
                        "Android zablokoval automatický start. Spusť přepis ručně."
                }
            } else if (state == TelephonyManager.CALL_STATE_IDLE &&
                running && TranscriptStore.autoStarted
            ) {
                TranscriptionService.stop(this)
            }
        }.also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        monitor?.stop()
        monitor = null
        super.onDestroy()
    }
}
'''

FILES[KT + "MainActivity.kt"] = r'''package cz.prepis.hovoru

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0B0B0F)) { Screen() }
            }
        }
    }
}

@Composable
fun Screen() {
    val ctx = LocalContext.current
    val activity = ctx as ComponentActivity
    val clipboard = LocalClipboardManager.current

    val status by TranscriptStore.status.collectAsState()
    val finalSegments by TranscriptStore.finalSegments.collectAsState()
    val interim by TranscriptStore.interim.collectAsState()
    val error by TranscriptStore.error.collectAsState()
    val warning by TranscriptStore.warning.collectAsState()
    val callActive by TranscriptStore.callActive.collectAsState()

    var apiKey by remember { mutableStateOf(Prefs.apiKey(ctx)) }
    var keepAwake by remember { mutableStateOf(Prefs.keepAwake(ctx)) }
    var autoStart by remember { mutableStateOf(Prefs.autoStart(ctx)) }

    val running = status == TranscriptStore.Status.RUNNING

    fun hasMic() = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasMic()) TranscriptionService.start(ctx)
        else Toast.makeText(ctx, "Bez oprávnění mikrofonu přepis nepůjde", Toast.LENGTH_LONG).show()
    }

    fun startNow() {
        val need = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        if (need.isEmpty()) TranscriptionService.start(ctx)
        else permLauncher.launch(need.toTypedArray())
    }

    LaunchedEffect(keepAwake, running) {
        if (keepAwake && running) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    val statusText = when (status) {
        TranscriptStore.Status.READY -> "Připraveno"
        TranscriptStore.Status.RUNNING -> "Přepis běží..."
        TranscriptStore.Status.ERROR -> "Chyba připojení"
    }
    val statusColor = when (status) {
        TranscriptStore.Status.READY -> Color(0xFF2E7D32)
        TranscriptStore.Status.RUNNING -> Color(0xFF1565C0)
        TranscriptStore.Status.ERROR -> Color(0xFFC62828)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Stav
        Box(
            Modifier
                .fillMaxWidth()
                .background(statusColor, RoundedCornerShape(12.dp))
                .padding(14.dp)
        ) {
            Column {
                Text(statusText, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (callActive) Text("Hovor probíhá", color = Color.White, fontSize = 14.sp)
                if (status == TranscriptStore.Status.ERROR && error.isNotEmpty())
                    Text(error, color = Color.White, fontSize = 14.sp)
            }
        }
        if (warning.isNotEmpty()) {
            Text(warning, color = Color(0xFFFFB74D), fontSize = 14.sp)
        }

        // Nastavení
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("DEEPGRAM_API_KEY") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                Prefs.setApiKey(ctx, apiKey)
                Toast.makeText(ctx, "Klíč uložen", Toast.LENGTH_SHORT).show()
            }) { Text("Uložit klíč") }
            OutlinedButton(onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${ctx.packageName}"))
                )
            }) { Text("Mikrofon") }
            OutlinedButton(onClick = {
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }) { Text("Zpřístupnění") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = keepAwake, onCheckedChange = {
                keepAwake = it; Prefs.setKeepAwake(ctx, it)
            })
            Text("  Nechat displej svítit", color = Color.White)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = autoStart, onCheckedChange = {
                autoStart = it; Prefs.setAutoStart(ctx, it)
            })
            Text("  Automaticky při hovoru (vyžaduje službu Zpřístupnění)", color = Color.White, fontSize = 13.sp)
        }

        // Start / stop
        Button(
            onClick = { if (running) TranscriptionService.stop(ctx) else startNow() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running) Color(0xFFC62828) else Color(0xFF2E7D32)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            Text(if (running) "Zastavit přepis" else "Spustit přepis", fontSize = 20.sp)
        }

        // Titulky
        val captions = buildAnnotatedString {
            finalSegments.forEachIndexed { index, segment ->
                if (index > 0) append("\n")
                val speakerColor = when (segment.speaker) {
                    0 -> Color(0xFF38BDF8)
                    1 -> Color(0xFFFACC15)
                    else -> Color(0xFF4ADE80)
                }
                withStyle(SpanStyle(color = speakerColor)) {
                    when (segment.speaker) {
                        0 -> withStyle(
                            SpanStyle(
                                color = speakerColor.copy(alpha = 0.75f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        ) { append("Mluvčí 1: ") }
                        1 -> withStyle(
                            SpanStyle(
                                color = speakerColor.copy(alpha = 0.75f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                        ) { append("Mluvčí 2: ") }
                    }
                    append(segment.text)
                }
            }
            if (interim.isNotEmpty()) {
                if (finalSegments.isNotEmpty()) append("\n")
                withStyle(SpanStyle(color = Color(0xFF94A3B8))) { append(interim) }
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black, RoundedCornerShape(12.dp))
                .padding(12.dp)
                .verticalScroll(scroll)
        ) {
            Text(
                text = if (captions.isEmpty()) AnnotatedString("Zde se objeví přepis…") else captions,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                color = Color.Gray
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { TranscriptStore.clear() }) { Text("Vymazat text") }
            OutlinedButton(onClick = {
                val all = (TranscriptStore.fullPlainText() +
                    (if (interim.isNotEmpty()) "\n$interim" else "")).trim()
                clipboard.setText(AnnotatedString(all))
                Toast.makeText(ctx, "Zkopírováno", Toast.LENGTH_SHORT).show()
            }) { Text("Kopírovat") }
        }
    }
}
'''


def main():
    for path, content in FILES.items():
        folder = os.path.dirname(path)
        if folder:
            os.makedirs(folder, exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(content)
        print("vytvořeno:", path)
    print(f"\nHotovo, {len(FILES)} souborů. Teď to nahraj na GitHub (viz postup).")


if __name__ == "__main__":
    main()

