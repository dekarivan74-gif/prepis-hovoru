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

    fun captionFontSize(c: Context): Int =
        sp(c).getInt("caption_font_size", 24).takeIf { it in captionFontSizes } ?: 24
    fun setCaptionFontSize(c: Context, v: Int) {
        if (v in captionFontSizes) sp(c).edit().putInt("caption_font_size", v).apply()
    }

    fun speakerTheme(c: Context): Int =
        sp(c).getInt("speaker_theme", 0).coerceIn(0, speakerThemeCount - 1)
    fun setSpeakerTheme(c: Context, v: Int) {
        if (v in 0 until speakerThemeCount) sp(c).edit().putInt("speaker_theme", v).apply()
    }

    fun showOwnSpeech(c: Context): Boolean = sp(c).getBoolean("show_own_speech", true)
    fun setShowOwnSpeech(c: Context, v: Boolean) =
        sp(c).edit().putBoolean("show_own_speech", v).apply()

    fun ownSpeaker(c: Context): Int = sp(c).getInt("own_speaker", 0).coerceIn(0, 1)
    fun setOwnSpeaker(c: Context, v: Int) {
        if (v in 0..1) sp(c).edit().putInt("own_speaker", v).apply()
    }

    private val captionFontSizes = setOf(18, 24, 30, 36)
    const val speakerThemeCount = 3
}
