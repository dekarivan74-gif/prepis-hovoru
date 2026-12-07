package cz.prepis.hovoru

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class OutgoingCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_NEW_OUTGOING_CALL) {
            CallAutoStarter.onCallStarted(context)
        }
    }
}
