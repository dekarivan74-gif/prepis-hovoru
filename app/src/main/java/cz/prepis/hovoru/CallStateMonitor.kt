package cz.prepis.hovoru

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
    private var listening = false

    @RequiresApi(Build.VERSION_CODES.S)
    private class Cb(val f: (Int) -> Unit) : TelephonyCallback(),
        TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) = f(state)
    }

    @Suppress("DEPRECATION")
    fun start() {
        if (listening) return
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
            listening = true
        } catch (_: Exception) {
            modern = null
            legacy = null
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
        listening = false
    }
}
