Create a native Android app (Kotlin, Jetpack Compose) named "Self Study". Use the code below exactly. Keep your project's package name and add its `package` line to the Kotlin files. Do not replace the ElevenLabs SDK with the Gemini API.

## 1. settings.gradle.kts (inside dependencyResolutionManagement > repositories)

```kotlin
google()
mavenCentral()
maven { url = uri("https://jitpack.io") }
```

## 2. app/build.gradle.kts (add to dependencies; minSdk 24 or higher)

```kotlin
implementation("io.elevenlabs:elevenlabs-android:0.15.0")
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
```

## 3. AndroidManifest.xml (above <application>)

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.RECORD_AUDIO" />
<uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />
```

## 4. ChatViewModel.kt

```kotlin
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
                status = "Failed: ${e.message}"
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
```

## 5. MainActivity.kt

```kotlin
import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

private val Soft = lightColorScheme(
    primary = Color(0xFF7C6FDB),
    primaryContainer = Color(0xFFE6E1FF),
    background = Color(0xFFF8F7FD),
    surface = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = Soft) { ChatScreen() } }
    }
}

@Composable
fun ChatScreen(vm: ChatViewModel = viewModel()) {
    var input by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.toggleVoice()
    }
    LaunchedEffect(vm.messages.size) {
        if (vm.messages.isNotEmpty()) list.animateScrollToItem(vm.messages.lastIndex)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().padding(16.dp)) {
            Text("📚 Self Study", style = MaterialTheme.typography.headlineSmall)
            Text(vm.status, style = MaterialTheme.typography.labelMedium, color = Color.Gray)

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                state = list,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(vm.messages) { m ->
                    Box(
                        Modifier.fillMaxWidth(),
                        contentAlignment = if (m.mine) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (m.mine) MaterialTheme.colorScheme.primaryContainer else Color.White,
                            shadowElevation = 1.dp,
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) { Text(m.text, Modifier.padding(14.dp)) }
                    }
                }
            }

            Button(
                onClick = {
                    if (vm.voiceOn) vm.toggleVoice() else mic.launch(Manifest.permission.RECORD_AUDIO)
                },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (vm.voiceOn) "⏹ Stop voice" else "🎤 Talk") }

            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask about your syllabus…") },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                    maxLines = 3
                )
                TextButton(
                    onClick = { vm.send(input.trim()); input = "" },
                    enabled = input.isNotBlank() && !vm.busy
                ) { Text("Send") }
            }
        }
    }
}
```
