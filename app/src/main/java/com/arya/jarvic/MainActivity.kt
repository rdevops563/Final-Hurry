
package com.arya.jarvic

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Navy = Color(0xFF080D18)
private val Panel = Color(0xFF121C2D)
private val Cyan = Color(0xFF36C8F4)

class MainActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("hi", "IN"))
                ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }

        setContent {
            HurryScreen(
                onSpeak = { speak(it) }
            )
        }
    }

    private fun speak(text: String) {
        if (ttsReady) {
            tts?.speak(
                text,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "hurry_reply"
            )
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HurryScreen(
    onSpeak: (String) -> Unit,
    vm: JarvicViewModel = viewModel()
) {
    val context = LocalContext.current

    fun submitMessage(text: String) {
        val actionResult = AndroidActionRouter.handle(context, text)
        if (actionResult != null) vm.sendLocal(text, actionResult) else vm.send(text)
    }

    val messages by vm.messages.collectAsState()
    val busy by vm.busy.collectAsState()

    var input by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }
    var wakeEnabled by remember { mutableStateOf(true) }
    var guardianSamples by remember { mutableStateOf(SpeakerGuardian.enrolledCount(context)) }
    var guardianBusy by remember { mutableStateOf(false) }
    var guardianVerifying by remember {
        mutableStateOf((context as? MainActivity)?.intent?.getBooleanExtra("hurry_verify_voice", false) == true)
    }
    var guardianStatus by remember { mutableStateOf("Voice Guardian not enrolled") }
    val scope = rememberCoroutineScope()

    var micPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var startSpeech by remember { mutableStateOf(false) }
    var speechActive by remember { mutableStateOf(false) }
    var wakeRestart by remember { mutableStateOf(0) }

    val speechLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            val spoken = result.data
                ?.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS
                )
                ?.firstOrNull()

            if (!spoken.isNullOrBlank()) {
                submitMessage(spoken)
            } else {
                Log.d("HURRY", "No speech recognised")
            }
            speechActive = false
            wakeRestart++
        }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            micPermission = granted
        }

    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { _ -> }

    LaunchedEffect(micPermission) {
        if (micPermission && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun openSpeechRecognition() {
        speechActive = true
        context.startService(
            Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_STOP)
        )
        val intent = Intent(
            RecognizerIntent.ACTION_RECOGNIZE_SPEECH
        ).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                "hi-IN"
            )
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                "hi-IN"
            )
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                "HURRY is listening. Speak now."
            )
        }

        try {
            speechLauncher.launch(intent)
        } catch (error: Exception) {
            Log.e("HURRY", "Speech recognition launch failed", error)
        }
    }

    LaunchedEffect(Unit) {
        if (!micPermission) {
            permissionLauncher.launch(
                Manifest.permission.RECORD_AUDIO
            )
        }
    }

    LaunchedEffect(wakeEnabled, micPermission, busy, guardianBusy, guardianVerifying, speechActive, wakeRestart) {
        if (wakeEnabled && micPermission && !busy && !guardianBusy && !guardianVerifying && !speechActive) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_START)
                )
            } catch (error: Exception) {
                Log.e("HURRY", "Could not start wake service", error)
            }
        } else {
            context.startService(
                Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_STOP)
            )
        }
    }

    LaunchedEffect(Unit) {
        if ((context as? MainActivity)?.intent?.getBooleanExtra("hurry_verify_voice", false) == true) {
            (context as? MainActivity)?.intent?.removeExtra("hurry_verify_voice")
            // Release the wake-word microphone before opening a separate verification recording.
            context.startService(Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_STOP))
            guardianVerifying = true
            try {
                if (SpeakerGuardian.isEnrolled(context)) {
                    guardianStatus = "Speak your enrolled phrase for 4 seconds…"
                    onSpeak("Voice Guardian. Please say: My voice unlocks HURRY assistant. Repeat it twice.")
                    delay(900)
                    val verified = withContext(Dispatchers.IO) { SpeakerGuardian.verify(context) }
                    if (verified) {
                        guardianStatus = "Voice verified"
                        startSpeech = true
                    } else {
                        guardianStatus = "Voice not recognized. Access denied."
                        vm.sendLocal("Voice Guardian", guardianStatus)
                    }
                } else {
                    startSpeech = true
                }
            } catch (error: Exception) {
                guardianStatus = error.message ?: "Voice verification failed."
                vm.sendLocal("Voice Guardian", guardianStatus)
            } finally {
                guardianVerifying = false
                wakeRestart++
            }
        }
    }

    LaunchedEffect(startSpeech) {
        if (startSpeech) {
            startSpeech = false
            openSpeechRecognition()
        }
    }

    // Automatically speak every new assistant reply.
    LaunchedEffect(messages, busy, speakReplies) {
        val latest = messages.lastOrNull()

        if (
            !busy &&
            speakReplies &&
            messages.size > 1 &&
            latest != null &&
            !latest.fromUser
        ) {
            onSpeak(latest.text)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cyan,
            background = Navy,
            surface = Panel,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF101E34),
                            Navy
                        )
                    )
                )
        ) {

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 20.dp,
                        vertical = 18.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "HURRY",
                        color = Cyan,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black
                    )

                    Text(
                        "PERSONAL AI ASSISTANT",
                        color = Color.LightGray,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Text(
                    if (wakeEnabled && micPermission && !busy)
                        "● LISTENING"
                    else
                        "● READY",
                    color = Color(0xFF69E6A6),
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .background(
                        Panel,
                        RoundedCornerShape(18.dp)
                    )
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Voice & chat mode",
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        "Hindi + English • Say HURRY to wake",
                        color = Color.LightGray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Switch(
                    checked = wakeEnabled,
                    onCheckedChange = {
                        wakeEnabled = it
                    }
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Voice replies",
                    color = Color.LightGray,
                    modifier = Modifier.weight(1f)
                )

                Switch(
                    checked = speakReplies,
                    onCheckedChange = {
                        speakReplies = it
                    }
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .background(Panel, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("VOICE GUARDIAN", color = Cyan, fontWeight = FontWeight.Bold)
                    Text(
                        if (guardianSamples >= SpeakerGuardian.REQUIRED_SAMPLES)
                            "Enrolled · $guardianSamples/10 voice samples"
                        else "Enrollment · $guardianSamples/10 samples",
                        color = Color.LightGray,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Repeat the same phrase for each sample: “My voice unlocks HURRY assistant.”", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                    Text(guardianStatus, color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Button(
                        enabled = !guardianBusy && micPermission && guardianSamples < SpeakerGuardian.REQUIRED_SAMPLES,
                        onClick = {
                            scope.launch {
                                guardianBusy = true
                                guardianStatus = "Repeat: My voice unlocks HURRY assistant."
                                context.startService(Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_STOP))
                                try {
                                    guardianSamples = SpeakerGuardian.recordEnrollmentSample(context)
                                    guardianStatus = if (guardianSamples >= SpeakerGuardian.REQUIRED_SAMPLES)
                                        "Voice profile saved on this phone."
                                    else "Sample saved. Record the next sample."
                                } catch (e: Exception) {
                                    guardianStatus = e.message ?: "Enrollment failed."
                                } finally {
                                    guardianBusy = false
                                    wakeRestart++
                                }
                            }
                        }
                    ) { Text(if (guardianBusy) "Recording…" else "Record sample") }
                    if (guardianSamples >= SpeakerGuardian.REQUIRED_SAMPLES) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    guardianBusy = true
                                    guardianStatus = "Say: My voice unlocks HURRY assistant."
                                    context.startService(Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_STOP))
                                    try {
                                        val ok = SpeakerGuardian.verify(context)
                                        guardianStatus = if (ok) "Voice verified successfully." else "Voice did not match."
                                    } catch (e: Exception) {
                                        guardianStatus = e.message ?: "Verification failed."
                                    } finally {
                                        guardianBusy = false
                                        wakeRestart++
                                    }
                                }
                            },
                            enabled = !guardianBusy && micPermission
                        ) { Text("Test voice") }
                    }
                    if (guardianSamples > 0) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    SpeakerGuardian.clear(context)
                                    guardianSamples = 0
                                    guardianStatus = "Voice profile cleared. Enroll again."
                                }
                            },
                            enabled = !guardianBusy
                        ) { Text("Reset") }
                    }
                }
            }

            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(messages) { _, msg ->

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            if (msg.fromUser)
                                Arrangement.End
                            else
                                Arrangement.Start
                    ) {
                        Column(
                            Modifier
                                .widthIn(max = 310.dp)
                                .background(
                                    if (msg.fromUser)
                                        Color(0xFF164D68)
                                    else
                                        Panel,
                                    RoundedCornerShape(18.dp)
                                )
                                .padding(14.dp)
                        ) {
                            Text(
                                if (msg.fromUser) "YOU" else "HURRY",
                                color = if (msg.fromUser)
                                    Color(0xFF9DEBFF)
                                else
                                    Cyan,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(Modifier.height(5.dp))

                            Text(
                                msg.text,
                                color = Color.White
                            )

                            if (!msg.fromUser && speakReplies) {
                                TextButton(
                                    onClick = {
                                        onSpeak(msg.text)
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(
                                        "▶ Listen",
                                        color = Cyan
                                    )
                                }
                            }
                        }
                    }
                }

                if (busy) {
                    item {
                        Text(
                            "HURRY is thinking…",
                            color = Cyan,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text("Ask HURRY anything…")
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (input.isNotBlank() && !busy) {
                                submitMessage(input)
                                input = ""
                            }
                        }
                    )
                )

                Spacer(Modifier.width(6.dp))

                IconButton(
                    onClick = {
                        if (micPermission) {
                            openSpeechRecognition()
                        } else {
                            permissionLauncher.launch(
                                Manifest.permission.RECORD_AUDIO
                            )
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(Panel, CircleShape)
                ) {
                    Icon(
                        Icons.Default.Mic,
                        "Speak",
                        tint = Cyan
                    )
                }

                Spacer(Modifier.width(4.dp))

                IconButton(
                    onClick = {
                        if (input.isNotBlank() && !busy) {
                            submitMessage(input)
                            input = ""
                        }
                    },
                    enabled = input.isNotBlank() && !busy,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Cyan, CircleShape)
                ) {
                    Icon(
                        Icons.Default.Send,
                        "Send",
                        tint = Navy
                    )
                }
            }

            Text(
                "HURRY can make mistakes. Review actions before confirming.",
                color = Color.Gray,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 8.dp)
            )
        }
    }
}
