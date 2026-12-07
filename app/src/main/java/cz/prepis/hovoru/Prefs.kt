package cz.prepis.hovoru

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("prepis", Context.MODE_PRIVATE)

    fun apiKey(c: Context): String = sp(c).getString("api_key", "") ?: ""
    fun setApiKey(c: Context, v: String) = sp(c).edit().putString("api_key", v.trim()).apply()

    fun keepAwake(c: Context): Boolean = sp(c).getBoolean("keep_awake", true)
    fun setKeepAwake(c: Context, v: Boolean) = sp(c).edit().putBoolean("keep_awake", v).apply()

    fun autoStart(c: Context): Boolean = sp(c).getBoolean("auto_start", false)
    fun setAutoStart(c: Context, v: Boolean) = sp(c).edit().putBoolean("auto_start", v).apply()

    fun hideMyVoice(c: Context): Boolean = sp(c).getBoolean("hide_my_voice", true)
    fun setHideMyVoice(c: Context, v: Boolean) =
        sp(c).edit().putBoolean("hide_my_voice", v).apply()
}
