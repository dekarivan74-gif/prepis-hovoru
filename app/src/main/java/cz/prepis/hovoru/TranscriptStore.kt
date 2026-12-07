package cz.prepis.hovoru

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

object TranscriptStore {
    enum class Status { READY, RUNNING, ERROR }

    val status = MutableStateFlow(Status.READY)
    val finalText = MutableStateFlow("")
    val interim = MutableStateFlow("")
    val error = MutableStateFlow("")
    val warning = MutableStateFlow("")
    val callActive = MutableStateFlow(false)

    @Volatile var autoStarted = false

    fun begin() {
        error.value = ""
        warning.value = ""
        interim.value = ""
        status.value = Status.RUNNING
    }

    fun appendFinal(t: String) {
        finalText.update { if (it.isEmpty()) t else "$it\n$t" }
    }

    fun clear() {
        finalText.value = ""
        interim.value = ""
    }
}
