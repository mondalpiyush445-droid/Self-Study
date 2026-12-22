package com.example

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.elevenlabs.ConversationClient
import io.elevenlabs.ConversationConfig
import io.elevenlabs.ConversationSession
import io.elevenlabs.models.ConversationStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

private const val AGENT_ID = "agent_8001maet7xz0eeytrmbp9fqcrrep"

data class Msg(val text: String, val mine: Boolean)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    val messages = mutableStateListOf<Msg>()
    var voiceOn by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var status by mutableStateOf("Ready")
        private set

    private var session: ConversationSession? = null
    private var generation = 0 // ignores callbacks from old sessions

    private suspend fun connect(voice: Boolean): ConversationSession {
        close()
        val id = generation
        fun onMain(block: () -> Unit) {
            viewModelScope.launch { if (id == generation) block() }
        }
        status = "Connecting…"
        val s = ConversationClient.startSession(
            ConversationConfig(
                agentId = AGENT_ID,
                textOnly = !voice,
                onUserTranscriptEvent = { t, _ -> onMain { if (voice) messages.add(Msg(t, true)) } },
                onAgentResponseEvent = { t, _ -> onMain { messages.add(Msg(t, false)) } },
                onStatusChange = { st ->
                    onMain {
                        status = st.name.lowercase().replaceFirstChar { it.uppercase() }
                        if (st == ConversationStatus.DISCONNECTED) { session = null; voiceOn = false }
                    }
                },
                onError = { code, m -> onMain { status = "Error $code: ${m.orEmpty()}" } }
            ),
            getApplication<Application>()
        )
        session = s
        withTimeout(15_000) { s.status.first { it == ConversationStatus.CONNECTED } }
        voiceOn = voice
        return s
    }

    private suspend fun close() {
        generation++
        session?.endSession()
        session = null
        voiceOn = false
    }

    private fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: TimeoutCancellationException) {
                status = "Connection timed out"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = status = "Failed: ${generateSequence<Throwable>(e) { it.cause }.last()}"
            } finally {
                busy = false
            }
        }
    }

    fun send(text: String) = run {
        val s = session ?: connect(false)
        s.sendUserMessage(text)
        messages.add(Msg(text, true))
    }

    fun toggleVoice() = run {
        if (voiceOn) { close(); status = "Ready" } else connect(true)
    }

    override fun onCleared() {
        val s = session ?: return
        CoroutineScope(Dispatchers.Main).launch { s.endSession() }
    }
}
