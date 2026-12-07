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

    override fun onServiceConnected() {
        super.onServiceConnected()
        monitor = CallStateMonitor(this) { state ->
            val offhook = state == TelephonyManager.CALL_STATE_OFFHOOK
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
