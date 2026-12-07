package cz.prepis.hovoru

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent

/**
 * Nečte obrazovku. Jen drží proces naživu a při hovoru (pokud je zapnuté
 * "Automaticky při hovoru") se pokusí spustit / zastavit přepis.
 * Start služby na pozadí může Android 12–14 odmítnout – je to best-effort.
 */
class KeepAliveAccessibilityService : AccessibilityService() {

    private var monitor: CallStateMonitor? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingDelayedLaunch: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        var previousCallState = TelephonyManager.CALL_STATE_IDLE
        monitor = CallStateMonitor(this) { state ->
            pendingDelayedLaunch?.let(mainHandler::removeCallbacks)
            pendingDelayedLaunch = null
            val offhook = state == TelephonyManager.CALL_STATE_OFFHOOK
            val outgoingAnswered = previousCallState == TelephonyManager.CALL_STATE_IDLE && offhook
            previousCallState = state
            TranscriptStore.callActive.value = offhook
            val running = TranscriptStore.status.value == TranscriptStore.Status.RUNNING

            if (offhook && Prefs.autoStart(this)) {
                if (!running) {
                    try {
                        TranscriptionService.start(this, auto = true)
                    } catch (e: Exception) {
                        TranscriptStore.error.value =
                            "Android zablokoval automatický start. Spusť přepis ručně."
                    }
                }
                bringMainActivityToFront()
                if (outgoingAnswered) {
                    val delayedLaunch = Runnable {
                        pendingDelayedLaunch = null
                        if (TranscriptStore.callActive.value && Prefs.autoStart(this)) {
                            bringMainActivityToFront()
                        }
                    }
                    pendingDelayedLaunch = delayedLaunch
                    mainHandler.postDelayed(delayedLaunch, 1500L)
                }
            } else if (state == TelephonyManager.CALL_STATE_IDLE &&
                running && TranscriptStore.autoStarted
            ) {
                TranscriptionService.stop(this)
            }
        }.also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        monitor?.start()
        if (
            event != null &&
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            TranscriptStore.callActive.value &&
            Prefs.autoStart(this) &&
            event.isSystemDialerWindow()
        ) {
            bringMainActivityToFront()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        pendingDelayedLaunch = null
        monitor?.stop()
        monitor = null
        super.onDestroy()
    }

    private fun bringMainActivityToFront() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(this)) {
            return
        }
        try {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            )
        } catch (e: Exception) {
            TranscriptStore.warning.value =
                "Nelze automaticky otevřít titulky. Otevři aplikaci ručně."
        }
    }

    private fun AccessibilityEvent.isSystemDialerWindow(): Boolean {
        val eventPackage = packageName?.toString()?.lowercase().orEmpty()
        if (eventPackage.isEmpty() || eventPackage == this@KeepAliveAccessibilityService.packageName) {
            return false
        }
        val eventClass = className?.toString()?.lowercase().orEmpty()
        return listOf("dialer", "incall", "in_call", "telecom", "phone")
            .any { eventPackage.contains(it) || eventClass.contains(it) } ||
            eventClass.contains("callactivity")
    }
}
