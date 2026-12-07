package cz.prepis.hovoru

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import kotlin.math.sqrt

class AudioCapture(
    private val onData: (ByteArray, Int) -> Unit,
    private val onSilence: () -> Unit,
    private val onSound: () -> Unit,
    private val shouldHideMyVoice: () -> Boolean = { true }
) {
    @Volatile private var running = false
    private var record: AudioRecord? = null
    private var thread: Thread? = null
    private val effects = mutableListOf<AudioEffect>()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (min <= 0) return false
        val size = maxOf(min, 6400)

        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_CALL,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        var activeSource: Int? = null
        for (src in sources) {
            val r: AudioRecord? = try {
                AudioRecord(
                    src, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, size
                )
            } catch (e: Exception) {
                null
            }
            if (r == null) continue
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); continue }
            try {
                r.startRecording()
            } catch (e: Exception) {
                r.release(); continue
            }
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) { r.release(); continue }
            record = r
            activeSource = src
            break
        }
        val rec = record ?: return false

        if (AcousticEchoCanceler.isAvailable()) {
            enableEffect("AcousticEchoCanceler") {
                AcousticEchoCanceler.create(rec.audioSessionId)
            }
        }
        if (NoiseSuppressor.isAvailable()) {
            enableEffect("NoiseSuppressor") {
                NoiseSuppressor.create(rec.audioSessionId)
            }
        }
        if (AutomaticGainControl.isAvailable()) {
            enableEffect("AutomaticGainControl") {
                AutomaticGainControl.create(rec.audioSessionId)
            }
        }

        val duckLocalSpeech = activeSource != MediaRecorder.AudioSource.VOICE_CALL
        running = true
        thread = Thread({
            val buf = ByteArray(3200) // 100 ms
            val speechDucker = if (duckLocalSpeech) LocalSpeechDucker() else null
            var quiet = 0
            var warned = false
            while (running) {
                val n = rec.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == 0) continue

                var silent = true
                for (i in 0 until n) {
                    if (buf[i].toInt() != 0) { silent = false; break }
                }
                if (silent) {
                    quiet++
                    if (quiet >= 30 && !warned) { warned = true; onSilence() }
                } else {
                    quiet = 0
                    if (warned) { warned = false; onSound() }
                }
                if (speechDucker != null && shouldHideMyVoice() &&
                    speechDucker.shouldSuppress(buf, n)
                ) {
                    buf.fill(0, 0, n)
                }
                onData(buf, n)
            }
        }, "audio-capture").also { it.start() }
        return true
    }

    private fun enableEffect(name: String, create: () -> AudioEffect?) {
        try {
            val effect = create() ?: return
            val result = effect.setEnabled(true)
            if (result == AudioEffect.SUCCESS) {
                effects += effect
            } else {
                effect.release()
                Log.w(TAG, "Unable to enable $name (status $result)")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to initialize $name", e)
        }
    }

    fun stop() {
        running = false
        try { record?.stop() } catch (_: Exception) {}
        try { thread?.join(1000) } catch (_: InterruptedException) {}
        effects.forEach { try { it.release() } catch (_: Exception) {} }
        effects.clear()
        try { record?.release() } catch (_: Exception) {}
        record = null
        thread = null
    }

    private class LocalSpeechDucker {
        private var noiseFloor = INITIAL_NOISE_FLOOR
        private var previousRms = 0.0

        fun shouldSuppress(bytes: ByteArray, length: Int): Boolean {
            val sampleCount = length / 2
            if (sampleCount == 0) return false

            var sumSquares = 0L
            var index = 0
            while (index + 1 < length) {
                val sample = (
                    (bytes[index + 1].toInt() shl 8) or
                        (bytes[index].toInt() and 0xFF)
                    ).toShort().toInt()
                sumSquares += sample.toLong() * sample
                index += 2
            }
            val rms = sqrt(sumSquares.toDouble() / sampleCount)
            val highEnergy = rms > maxOf(noiseFloor * ENERGY_RATIO, MINIMUM_RMS)
            val suddenOnset = rms > maxOf(noiseFloor * ONSET_RATIO, MINIMUM_ONSET_RMS) &&
                rms > previousRms * ONSET_CHANGE_RATIO &&
                rms - previousRms > MINIMUM_ONSET_CHANGE
            val suppress = highEnergy || suddenOnset

            if (!suppress) {
                val adaptation = if (rms < noiseFloor) 0.12 else 0.02
                noiseFloor += (rms - noiseFloor) * adaptation
            }
            previousRms = rms
            return suppress
        }

        private companion object {
            const val INITIAL_NOISE_FLOOR = 400.0
            const val ENERGY_RATIO = 3.5
            const val ONSET_RATIO = 2.5
            const val MINIMUM_RMS = 1700.0
            const val MINIMUM_ONSET_RMS = 1400.0
            const val ONSET_CHANGE_RATIO = 1.8
            const val MINIMUM_ONSET_CHANGE = 700.0
        }
    }

    private companion object {
        const val TAG = "AudioCapture"
    }
}
