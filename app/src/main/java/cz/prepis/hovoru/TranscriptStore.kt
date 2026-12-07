package cz.prepis.hovoru

import kotlinx.coroutines.flow.MutableStateFlow

data class TranscriptSegment(val speaker: Int, val text: String)

object TranscriptStore {
    enum class Status { READY, RUNNING, ERROR }

    val status = MutableStateFlow(Status.READY)
    val finalSegments = MutableStateFlow<List<TranscriptSegment>>(emptyList())
    val interim = MutableStateFlow("")
    val interimSpeaker = MutableStateFlow(0)
    val error = MutableStateFlow("")
    val warning = MutableStateFlow("")
    val callActive = MutableStateFlow(false)

    @Volatile var autoStarted = false

    fun begin() {
        error.value = ""
        warning.value = ""
        interim.value = ""
        interimSpeaker.value = 0
        status.value = Status.RUNNING
    }

    fun appendFinal(text: String, speaker: Int) {
        finalSegments.value = finalSegments.value + TranscriptSegment(speaker, text)
    }

    fun fullPlainText(): String = finalSegments.value.joinToString("\n") { it.text }

    fun setInterim(text: String, speaker: Int) {
        interim.value = text
        interimSpeaker.value = speaker
    }

    fun clear() {
        finalSegments.value = emptyList()
        interim.value = ""
        interimSpeaker.value = 0
    }
}
