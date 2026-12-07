package cz.prepis.hovoru

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeepgramClient(
    private val context: Context,
    private val apiKey: String,
    private val listener: Listener
) {
    interface Listener {
        fun onOpen()
        fun onTranscript(text: String, isFinal: Boolean, speakerId: Int)
        fun onError(message: String)
        fun onClosed()
    }

    companion object {
        // Když by Nova-3 pro češtinu vracela HTTP 400, zkus model=nova-2.
        private const val URL = "wss://api.deepgram.com/v1/listen"

        private fun transcriptionLanguage(locale: Locale): String = when (locale.language) {
            "zh" -> "zh"
            "en" -> "en"
            else -> "cs"
        }
    }

    private val http = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private var ws: WebSocket? = null

    fun connect() {
        val req = Request.Builder()
            .url(
                "$URL?model=nova-3&language=${transcriptionLanguage(Locale.getDefault())}" +
                    "&encoding=linear16&sample_rate=16000" +
                    "&interim_results=true&smart_format=true&diarize=true"
            )
            .addHeader("Authorization", "Token $apiKey")
            .build()

        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                listener.onOpen()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val j = JSONObject(text)
                    if (j.optString("type") != "Results") return
                    val alt = j.optJSONObject("channel")
                        ?.optJSONArray("alternatives")
                        ?.optJSONObject(0)
                    val transcript = alt?.optString("transcript").orEmpty()
                    val isFinal = j.optBoolean("is_final")
                    val words = alt?.optJSONArray("words")
                    if (words == null || words.length() == 0) {
                        if (transcript.isNotBlank()) {
                            listener.onTranscript(transcript, isFinal, 0)
                        }
                        return
                    }

                    var currentSpeaker: Int? = null
                    val currentText = StringBuilder()
                    fun dispatchSegment() {
                        val speaker = currentSpeaker ?: return
                        if (currentText.isNotEmpty()) {
                            listener.onTranscript(currentText.toString(), isFinal, speaker)
                            currentText.setLength(0)
                        }
                    }

                    for (index in 0 until words.length()) {
                        val word = words.optJSONObject(index) ?: continue
                        val wordText = word.optString("punctuated_word")
                            .ifBlank { word.optString("word") }
                        if (wordText.isBlank()) continue

                        val speaker = word.optInt("speaker", 0)
                        if (currentSpeaker != speaker) {
                            dispatchSegment()
                            currentSpeaker = speaker
                        }
                        if (currentText.isNotEmpty()) currentText.append(' ')
                        currentText.append(wordText)
                    }
                    dispatchSegment()
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code
                val msg = when (code) {
                    401, 403 -> context.getString(R.string.deepgram_invalid_key, code)
                    400 -> context.getString(R.string.deepgram_request_rejected)
                    null -> t.message ?: context.getString(R.string.connection_failed)
                    else -> context.getString(R.string.http_error, code)
                }
                listener.onError(msg)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                listener.onClosed()
            }
        })
    }

    fun sendAudio(buf: ByteArray, len: Int) {
        ws?.send(buf.toByteString(0, len))
    }

    fun close() {
        try {
            ws?.send("{\"type\":\"CloseStream\"}")
            ws?.close(1000, null)
        } catch (_: Exception) {
        }
        ws = null
    }
}
