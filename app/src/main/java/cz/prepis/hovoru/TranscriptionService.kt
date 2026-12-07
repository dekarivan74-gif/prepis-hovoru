package cz.prepis.hovoru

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
