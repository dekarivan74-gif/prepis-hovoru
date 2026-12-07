package cz.prepis.hovoru

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent

/**
 * Nečte obrazovku. Jen drží proces naživu a při hovoru (pokud je zapnuté
 * "Automaticky při hovoru") se pokusí spustit / zastavit přepis.
 * Start služby na pozadí může Android 12–14 odmítnout – je to best-effort.
 */
class KeepAliveAccessibilityService : AccessibilityService() {

    private var monitor: CallStateMonitor? = null
    private var lastMainActivityLaunchAt: Long? = null
    private var previousCallState = TelephonyManager.CALL_STATE_IDLE

    override fun onServiceConnected() {
        super.onServiceConnected()
        monitor = CallStateMonitor(this) { state ->
            val offhook = state == TelephonyManager.CALL_STATE_OFFHOOK
            TranscriptStore.callActive.value = offhook

            if (offhook && Prefs.autoStart(this)) {
                if (previousCallState != TelephonyManager.CALL_STATE_OFFHOOK) {
                    CallAutoStarter.onCallStarted(this)
                }
                bringMainActivityToFront()
            } else if (state == TelephonyManager.CALL_STATE_IDLE) {
                CallAutoStarter.onCallEnded()
                if (TranscriptStore.status.value == TranscriptStore.Status.RUNNING &&
                    TranscriptStore.autoStarted
                ) {
                    TranscriptionService.stop(this)
                }
            }
            previousCallState = state
        }.also { it.start() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        monitor?.start()
        if (
            event != null &&
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            TranscriptStore.callActive.value &&
            Prefs.autoStart(this) &&
            event.packageName?.toString() != packageName
        ) {
            bringMainActivityToFront()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        monitor?.stop()
        monitor = null
        super.onDestroy()
    }

    private fun bringMainActivityToFront() {
        val now = SystemClock.elapsedRealtime()
        if (lastMainActivityLaunchAt?.let { now - it < LAUNCH_COOLDOWN_MS } == true) return
        lastMainActivityLaunchAt = now
        try {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            )
        } catch (e: Exception) {
            TranscriptStore.warning.value =
                "Nelze automaticky otevřít titulky. Otevři aplikaci ručně."
        }
    }

    private companion object {
        const val LAUNCH_COOLDOWN_MS = 1_000L
    }
}
