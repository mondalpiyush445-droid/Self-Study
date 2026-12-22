package com.example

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
