package cz.prepis.hovoru

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager

internal object CallAutoStarter {
    private val handler = Handler(Looper.getMainLooper())
    private val launchCallbacks = mutableListOf<Runnable>()

    fun onCallStarted(context: Context) {
        if (!Prefs.autoStart(context)) return

        try {
            TranscriptionService.start(context, auto = true)
        } catch (_: Exception) {
            TranscriptStore.error.value =
                "Android zablokoval automatický start. Spusť přepis ručně."
        }
        scheduleActivityLaunches(context.applicationContext)
    }

    fun onCallEnded() {
        synchronized(launchCallbacks) {
            launchCallbacks.forEach(handler::removeCallbacks)
            launchCallbacks.clear()
        }
    }

    private fun scheduleActivityLaunches(context: Context) {
        synchronized(launchCallbacks) {
            if (launchCallbacks.isNotEmpty()) return

            listOf(800L, 2_200L, 4_000L).forEach { delay ->
                val callback = object : Runnable {
                    override fun run() {
                        if (isCallActive(context)) bringMainActivityToFront(context)
                        synchronized(launchCallbacks) {
                            launchCallbacks.remove(this)
                        }
                    }
                }
                launchCallbacks.add(callback)
                handler.postDelayed(callback, delay)
            }
        }
    }

    private fun isCallActive(context: Context): Boolean {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            TranscriptStore.warning.value =
                "Nelze ověřit stav hovoru. Povol přístup ke stavu telefonu."
            return false
        }

        return try {
            val telephony =
                context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            telephony.callState == TelephonyManager.CALL_STATE_OFFHOOK
        } catch (_: SecurityException) {
            TranscriptStore.warning.value =
                "Nelze ověřit stav hovoru. Otevři aplikaci ručně."
            false
        }
    }

    private fun bringMainActivityToFront(context: Context) {
        try {
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            )
        } catch (_: Exception) {
            TranscriptStore.warning.value =
                "Nelze automaticky otevřít titulky. Otevři aplikaci ručně."
        }
    }
}
