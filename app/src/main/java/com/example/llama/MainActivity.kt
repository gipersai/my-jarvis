package com.example.llama
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.*
import kotlin.random.Random
data class ChatMessage(val id: Long = System.nanoTime(), val text: String, val isUser: Boolean, val isSystem: Boolean = false)
private data class AiDustParticle(val nx: Float, val ny: Float, val nz: Float, val sizeFactor: Float, val phase: Float, val isAccent: Boolean)
class MainActivity : AppCompatActivity() {
    private lateinit var engine: InferenceEngine
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        engine = AiChat.getInferenceEngine(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.data = Uri.parse("package:$packageName")
            startActivity(intent)
        }
        setContent {
            var isAuthenticated by remember { mutableStateOf(false) }
            if (!isAuthenticated) {
                JarvisCustomBiometricScreen(onAuthenticated = { isAuthenticated = true })
            } else {
                JarvisMainScreen(engine)
            }
        }
    }
    override fun onDestroy() {
        super.onDestroy()
        if (::engine.isInitialized) engine.destroy()
    }
}
@Composable
fun JarvisCustomBiometricScreen(onAuthenticated: () -> Unit) {
    val context = LocalContext.current
    var isScanning by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableStateOf(0f) }
    var statusText by remember { mutableStateOf("ПРИЛОЖИТЕ ПАЛЕЦ К СКАНЕРУ J.A.R.V.I.S.") }
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserY by infiniteTransition.animateFloat(
        initialValue = 0.15f, targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "laserY"
    )
    LaunchedEffect(isScanning) {
        if (isScanning) {
            statusText = "ИДЕНТИФИКАЦИЯ БИОМЕТРИИ..."
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            while (isScanning && scanProgress < 1f) {
                delay(30)
                scanProgress += 0.025f
                if ((scanProgress * 100).toInt() % 20 == 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
            if (scanProgress >= 1f) {
                statusText = "ЛИЧНОСТЬ ПОДТВЕРЖДЕНА"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                delay(250)
                onAuthenticated()
            }
        } else if (scanProgress < 1f) {
            scanProgress = 0f
            statusText = "ПРИЛОЖИТЕ ПАЛЕЦ К СКАНЕРУ J.A.R.V.I.S."
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF04070D)).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Box(Modifier.width(56.dp).height(8.dp).background(Color(0xFFFF6A00), RoundedCornerShape(4.dp)))
                Box(Modifier.width(56.dp).height(8.dp).background(Color(0xFFFF6A00), RoundedCornerShape(4.dp)))
            }
            Spacer(Modifier.height(20.dp))
            Text("J.A.R.V.I.S. SECURITY", color = Color(0xFF00F0FF), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(8.dp))
            Text(statusText, color = if (isScanning) Color(0xFF00F0FF) else Color(0xFFFF6A00), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
        AiParticleSphere(isSpeaking = isScanning, modifier = Modifier.size(230.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 16.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(116.dp)
                    .border(2.dp, if (isScanning) Color(0xFF00F0FF) else Color(0xFFFF6A00).copy(alpha = 0.7f), CircleShape)
                    .background(Color(0xFF071324), CircleShape)
                    .pointerInput(Unit) { detectTapGestures(onPress = { isScanning = true; tryAwaitRelease(); isScanning = false }) }
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    val cx = size.width / 2f; val cy = size.height / 2f; val maxR = size.minDimension / 2f
                    for (i in 1..4) {
                        val r = maxR * (i / 4f)
                        drawArc(
                            color = if (isScanning) Color(0xFF00F0FF) else Color(0xFF0051FF),
                            startAngle = -140f + (i * 15f), sweepAngle = 260f - (i * 20f), useCenter = false,
                            topLeft = Offset(cx - r, cy - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    drawArc(Color(0xFFFF6A00), -90f, 360f * scanProgress, false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                    if (isScanning) {
                        val yPos = size.height * laserY
                        drawLine(Color(0xFFFF6A00), Offset(0f, yPos), Offset(size.width, yPos), 3.dp.toPx())
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(if (isScanning) "СКАНИРОВАНИЕ: ${(scanProgress * 100).toInt()}%" else "УДЕРЖИВАЙТЕ ДЛЯ ДОСТУПА", color = Color.Gray, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
@Composable
fun AiParticleSphere(isSpeaking: Boolean, modifier: Modifier = Modifier) {
    val particles = remember {
        val rnd = Random(42)
        List(150) { i ->
            val phi = acos(1f - 2f * (i + 0.5f) / 150f)
            val theta = (PI * (1f + sqrt(5f)) * i).toFloat()
            val shell = 0.55f + rnd.nextFloat() * 0.45f
            AiDustParticle(
                nx = cos(theta) * sin(phi) * shell,
                ny = sin(theta) * sin(phi) * shell,
                nz = cos(phi) * shell,
                sizeFactor = 0.5f + rnd.nextFloat() * 0.9f,
                phase = rnd.nextFloat() * (2f * PI.toFloat()),
                isAccent = i % 5 == 0
            )
        }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "ai_dust")
    val time by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart), label = "time"
    )
    val voiceActivity by animateFloatAsState(
        targetValue = if (isSpeaking) 1f else 0f,
        animationSpec = tween(350, easing = FastOutSlowInEasing), label = "voiceActivity"
    )
    val neonCyan = Color(0xFF00F0FF); val deepBlue = Color(0xFF0066FF); val neonOrange = Color(0xFFFF7A1A)
    Canvas(modifier = modifier) {
        val cx = size.width / 2f; val cy = size.height / 2f; val baseRadius = size.minDimension * 0.36f
        val glowPulse = 1f + voiceActivity * 0.22f * sin(time * 6f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf((if (voiceActivity > 0.3f) neonOrange else neonCyan).copy(alpha = 0.28f + voiceActivity * 0.15f), deepBlue.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(cx, cy), radius = baseRadius * 1.35f * glowPulse
            ),
            radius = baseRadius * 1.35f * glowPulse, center = Offset(cx, cy)
        )
        val cosY = cos(time); val sinY = sin(time); val cosX = cos(time * 0.5f); val sinX = sin(time * 0.5f)
        for (p in particles) {
            val x1 = p.nx * cosY - p.nz * sinY; val z1 = p.nx * sinY + p.nz * cosY
            val y2 = p.ny * cosX - z1 * sinX; val z2 = p.ny * sinX + z1 * cosX
            val idleWave = sin(time * 2f + p.phase) * 0.05f
            val speechWave = sin(time * 9f + p.phase * 2.5f) * 0.24f + cos(time * 13f + p.ny * 6f) * 0.12f
            val displacement = 1f + idleWave + (speechWave * voiceActivity)
            val perspective = 1f / (1f - z2 * 0.35f)
            val px = cx + x1 * baseRadius * displacement * perspective
            val py = cy + y2 * baseRadius * displacement * perspective
            val depthAlpha = ((z2 + 1f) * 0.5f).coerceIn(0.2f, 1f)
            val dotRadius = 1.6.dp.toPx() * p.sizeFactor * perspective * (1f + voiceActivity * 0.25f)
            val particleColor = when {
                voiceActivity > 0.2f && p.isAccent -> lerp(neonCyan, neonOrange, voiceActivity)
                z2 > 0.35f -> lerp(neonCyan, Color.White, 0.45f)
                else -> lerp(deepBlue, neonCyan, depthAlpha)
            }
            if (z2 > 0.2f) drawCircle(particleColor.copy(alpha = depthAlpha * 0.25f), dotRadius * 2.3f, Offset(px, py))
            drawCircle(particleColor.copy(alpha = depthAlpha * 0.92f), dotRadius, Offset(px, py))
        }
    }
}
fun cleanJarvisText(raw: String): String {
    var t = raw
    val thinkRegex = Regex("(?s)(\\[Start thinking\\]|<think>).*?(\\[End thinking\\]|</think>)")
    t = t.replace(thinkRegex, "")
    val openIdx = listOf(t.indexOf("[Start thinking]"), t.indexOf("<think>")).filter { it >= 0 }.minOrNull()
    if (openIdx != null) t = t.substring(0, openIdx)
    return t.trim()
}
@Composable
fun JarvisMainScreen(engine: InferenceEngine) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var messages by remember { mutableStateOf(listOf(ChatMessage(text = "Доступ разрешен. Инициализация ядра...", isUser = false, isSystem = true))) }
    var input by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var isSpeakingTts by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isModelLoaded by remember { mutableStateOf(false) }
    var voiceEnabled by remember { mutableStateOf(true) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale("ru", "RU")
                instance?.setPitch(0.95f)
                instance?.setSpeechRate(1.05f)
                instance?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { isSpeakingTts = true }
                    override fun onDone(id: String?) { isSpeakingTts = false }
                    @Deprecated("Deprecated") override fun onError(id: String?) { isSpeakingTts = false }
                })
            }
        }
        instance
    }
    DisposableEffect(Unit) { onDispose { tts?.stop(); tts?.shutdown() } }
    val sendPrompt: (String) -> Unit = { rawText ->
        val userText = rawText.trim()
        if (userText.isNotEmpty() && isModelLoaded && !isThinking) {
            tts?.stop()
            isSpeakingTts = false
            messages = messages + ChatMessage(text = userText, isUser = true)
            isThinking = true
            scope.launch(Dispatchers.IO) {
                var rawReply = ""
                val replyId = System.nanoTime()
                messages = messages + ChatMessage(id = replyId, text = "▍", isUser = false)
                engine.sendUserPrompt(userText).collect { token ->
                    rawReply += token
                    val visible = cleanJarvisText(rawReply)
                    messages = messages.dropLast(1) + ChatMessage(id = replyId, text = if (visible.isEmpty()) "▍" else visible, isUser = false)
                }
                val finalClean = cleanJarvisText(rawReply).ifEmpty { rawReply.trim() }
                messages = messages.dropLast(1) + ChatMessage(id = replyId, text = finalClean, isUser = false)
                isThinking = false
                if (voiceEnabled && finalClean.isNotEmpty()) {
                    tts?.speak(finalClean, TextToSpeech.QUEUE_FLUSH, null, "jarvis_msg")
                }
            }
        }
    }
    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(p: Bundle?) { isListening = true }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() { isListening = false }
                    override fun onError(err: Int) { isListening = false }
                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!spoken.isNullOrBlank()) sendPrompt(spoken)
                    }
                    override fun onPartialResults(p: Bundle?) {
                        val part = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!part.isNullOrBlank()) input = part
                    }
                    override fun onEvent(t: Int, p: Bundle?) {}
                })
            }
        } else null
    }
    DisposableEffect(Unit) { onDispose { speechRecognizer?.destroy() } }
    val startListening = {
        tts?.stop()
        isSpeakingTts = false
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        speechRecognizer?.startListening(intent)
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else Toast.makeText(context, "Нужен доступ к микрофону", Toast.LENGTH_SHORT).show()
    }
    val sysPrompt = "Тебя зовут Джарвис. Ты мой личный локальный ИИ-помощник на Samsung Galaxy S25 Ultra. Никогда не называй себя Алисой или Qwen. Отвечай строго на русском языке, четко, уверенно и без лишних вступлений."
    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val modelFile = File("/sdcard/Download/model.gguf")
                if (modelFile.exists()) {
                    engine.loadModel(modelFile.absolutePath)
                    engine.setSystemPrompt(sysPrompt)
                    isModelLoaded = true
                    val readyText = "Ядро загружено. Голосовой модуль активен, сэр."
                    messages = messages + ChatMessage(text = readyText, isUser = false, isSystem = true)
                    if (voiceEnabled) tts?.speak(readyText, TextToSpeech.QUEUE_FLUSH, null, "jarvis_init")
                } else {
                    messages = messages + ChatMessage(text = "ОШИБКА: Файл /sdcard/Download/model.gguf не найден!", isUser = false, isSystem = true)
                }
            } catch (e: Exception) {
                messages = messages + ChatMessage(text = "ОШИБКА ЗАГРУЗКИ: ${e.message}", isUser = false, isSystem = true)
            }
        }
    }
    LaunchedEffect(messages.size, messages.lastOrNull()?.text) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF04070D))
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(8.dp))
                    .border(1.dp, (if (voiceEnabled) Color(0xFF00F0FF) else Color.Gray).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .background(Color(0xFF071324))
                    .clickable {
                        voiceEnabled = !voiceEnabled
                        if (!voiceEnabled) { tts?.stop(); isSpeakingTts = false }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(if (voiceEnabled) "ЗВУК: ВКЛ" else "ЗВУК: ВЫКЛ", color = if (voiceEnabled) Color(0xFF00F0FF) else Color.Gray, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Box(
                modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0xFF00F0FF).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .background(Color(0xFF071324))
                    .clickable {
                        tts?.stop(); isSpeakingTts = false
                        messages = listOf(ChatMessage(text = "Память диалога очищена. Жду команд.", isUser = false, isSystem = true))
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("СБРОС", color = Color(0xFF00F0FF), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(Modifier.width(40.dp).height(6.dp).background(Color(0xFFFF6A00), RoundedCornerShape(3.dp)))
                    Box(Modifier.width(40.dp).height(6.dp).background(Color(0xFFFF6A00), RoundedCornerShape(3.dp)))
                }
                Spacer(Modifier.height(2.dp))
                AiParticleSphere(isSpeaking = isThinking || isSpeakingTts || isListening, modifier = Modifier.size(120.dp))
                Text(
                    text = when {
                        !isModelLoaded -> "ЗАГРУЗКА ЯДРА..."
                        isListening -> "СЛУШАЮ КОМАНДУ..."
                        isThinking -> "ОБРАБОТКА ДАННЫХ..."
                        isSpeakingTts -> "ГОЛОСОВОЙ ОТВЕТ..."
                        else -> "J.A.R.V.I.S. // ОНЛАЙН"
                    },
                    color = if (isThinking || isListening || isSpeakingTts) Color(0xFFFF6A00) else Color(0xFF00F0FF).copy(alpha = 0.8f),
                    fontSize = 11.sp, fontFamily = FontFamily.Monospace
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
                .border(1.dp, Color(0xFF00F0FF).copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .background(Color(0xFF060E1A), RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(
                    message = msg,
                    onCopy = {
                        clipboardManager.setText(AnnotatedString(msg.text))
                        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(if (isListening) "Говорите..." else "Команда...", color = Color.Gray, fontSize = 14.sp, fontFamily = FontFamily.Monospace) },
                maxLines = 4,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF081426), unfocusedContainerColor = Color(0xFF081426),
                    focusedBorderColor = Color(0xFF00F0FF), unfocusedBorderColor = Color(0xFF0051FF).copy(alpha = 0.6f),
                    cursorColor = Color(0xFF00F0FF)
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .background(if (isListening) Color(0xFFFF6A00) else Color(0xFF081426))
                    .border(1.5.dp, if (isListening) Color(0xFFFF6A00) else Color(0xFF00F0FF).copy(alpha = 0.6f), CircleShape)
                    .clickable(enabled = isModelLoaded && !isThinking) {
                        if (isListening) {
                            speechRecognizer?.stopListening()
                            isListening = false
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startListening()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
            ) {
                Text(if (isListening) "■" else "🎤", color = if (isListening) Color.Black else Color(0xFF00F0FF), fontSize = 18.sp)
            }
            Spacer(Modifier.width(6.dp))
            val canSend = isModelLoaded && !isThinking && input.isNotBlank()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .background(if (canSend) Color(0xFF0051FF) else Color(0xFF0A192F))
                    .border(1.5.dp, if (canSend) Color(0xFF00F0FF) else Color(0xFF0051FF).copy(alpha = 0.3f), CircleShape)
                    .clickable(enabled = canSend) { val t = input; input = ""; sendPrompt(t) }
            ) {
                Text("➤", color = if (canSend) Color(0xFF00F0FF) else Color.Gray, fontSize = 19.sp)
            }
        }
    }
}
@Composable
fun MessageBubble(message: ChatMessage, onCopy: () -> Unit) {
    val alignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleShape = if (message.isUser) RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp) else RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp)
    val bgColor = when {
        message.isUser -> Color(0xFF1E140B)
        message.isSystem -> Color(0xFF091B2E)
        else -> Color(0xFF0A192F)
    }
    val borderColor = when {
        message.isUser -> Color(0xFFFF6A00).copy(alpha = 0.6f)
        message.isSystem -> Color(0xFF00F0FF).copy(alpha = 0.3f)
        else -> Color(0xFF00F0FF).copy(alpha = 0.55f)
    }
    val textColor = if (message.isUser) Color(0xFFFFB774) else Color(0xFFE0FCFF)
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(
            modifier = Modifier.widthIn(max = 310.dp).clip(bubbleShape).background(bgColor)
                .border(1.dp, borderColor, bubbleShape)
                .clickable(enabled = !message.isUser) { onCopy() }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                text = if (message.isUser) "ВЫ" else "J.A.R.V.I.S.",
                color = if (message.isUser) Color(0xFFFF6A00) else Color(0xFF00F0FF),
                fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(3.dp))
            Text(text = message.text, color = textColor, fontSize = 14.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
