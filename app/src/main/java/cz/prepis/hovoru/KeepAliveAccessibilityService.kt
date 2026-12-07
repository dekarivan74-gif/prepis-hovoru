package cz.prepis.hovoru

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
