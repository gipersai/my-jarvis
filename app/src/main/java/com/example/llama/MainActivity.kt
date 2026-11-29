package com.example.llama
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.foundation.*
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
import androidx.compose.ui.window.Dialog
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

data class JarvisTheme(val name: String, val primary: Color, val accent: Color, val bg: Color, val cardBg: Color)

val jarvisThemes = listOf(
    JarvisTheme("J.A.R.V.I.S. (Циан)", Color(0xFF00F0FF), Color(0xFFFF6A00), Color(0xFF04070D), Color(0xFF081426)),
    JarvisTheme("MARK 85 (Золото/Алый)", Color(0xFFFFC107), Color(0xFFFF1744), Color(0xFF0D0404), Color(0xFF220A0A)),
    JarvisTheme("MATRIX (Неон)", Color(0xFF00E676), Color(0xFF76FF03), Color(0xFF020A04), Color(0xFF071E0D)),
    JarvisTheme("STEALTH (Лёд)", Color(0xFFE0F7FA), Color(0xFF40C4FF), Color(0xFF05080C), Color(0xFF0E1722))
)

class JarvisSettings(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_hud_prefs", Context.MODE_PRIVATE)
    var themeIndex by mutableStateOf(prefs.getInt("theme", 0))
    var sphereSize by mutableStateOf(prefs.getFloat("sphereSize", 120f))
    var fontSize by mutableStateOf(prefs.getFloat("fontSize", 14f))
    var useMonoFont by mutableStateOf(prefs.getBoolean("useMono", true))
    var skipBio by mutableStateOf(prefs.getBoolean("skipBio", false))
    var ttsRate by mutableStateOf(prefs.getFloat("ttsRate", 1.05f))
    var ttsPitch by mutableStateOf(prefs.getFloat("ttsPitch", 0.95f))
    var sysPrompt by mutableStateOf(prefs.getString("sysPrompt", "Тебя зовут Джарвис. Ты мой личный локальный ИИ-помощник на Samsung Galaxy S25 Ultra. Никогда не называй себя Алисой или Qwen. Отвечай строго на русском языке, четко, уверенно и без лишних вступлений.") ?: "")

    fun save() {
        prefs.edit()
            .putInt("theme", themeIndex)
            .putFloat("sphereSize", sphereSize)
            .putFloat("fontSize", fontSize)
            .putBoolean("useMono", useMonoFont)
            .putBoolean("skipBio", skipBio)
            .putFloat("ttsRate", ttsRate)
            .putFloat("ttsPitch", ttsPitch)
            .putString("sysPrompt", sysPrompt)
            .apply()
    }
}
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
            val context = LocalContext.current
            val settings = remember { JarvisSettings(context) }
            var isAuthenticated by remember { mutableStateOf(settings.skipBio) }
            if (!isAuthenticated) {
                JarvisCustomBiometricScreen(settings = settings, onAuthenticated = { isAuthenticated = true })
            } else {
                JarvisMainScreen(engine = engine, settings = settings)
            }
        }
    }
    override fun onDestroy() {
        super.onDestroy()
        if (::engine.isInitialized) engine.destroy()
    }
}
@Composable
fun JarvisCustomBiometricScreen(settings: JarvisSettings, onAuthenticated: () -> Unit) {
    val context = LocalContext.current
    val theme = jarvisThemes[settings.themeIndex.coerceIn(jarvisThemes.indices)]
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
        modifier = Modifier.fillMaxSize().background(theme.bg).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Box(Modifier.width(56.dp).height(8.dp).background(theme.accent, RoundedCornerShape(4.dp)))
                Box(Modifier.width(56.dp).height(8.dp).background(theme.accent, RoundedCornerShape(4.dp)))
            }
            Spacer(Modifier.height(20.dp))
            Text("J.A.R.V.I.S. SECURITY", color = theme.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(8.dp))
            Text(statusText, color = if (isScanning) theme.primary else theme.accent, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
        AiParticleSphere(isSpeaking = isScanning, theme = theme, modifier = Modifier.size(230.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 16.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(116.dp)
                    .border(2.dp, if (isScanning) theme.primary else theme.accent.copy(alpha = 0.7f), CircleShape)
                    .background(theme.cardBg, CircleShape)
                    .pointerInput(Unit) { detectTapGestures(onPress = { isScanning = true; tryAwaitRelease(); isScanning = false }) }
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    val cx = size.width / 2f; val cy = size.height / 2f; val maxR = size.minDimension / 2f
                    for (i in 1..4) {
                        val r = maxR * (i / 4f)
                        drawArc(
                            color = if (isScanning) theme.primary else theme.primary.copy(alpha = 0.45f),
                            startAngle = -140f + (i * 15f), sweepAngle = 260f - (i * 20f), useCenter = false,
                            topLeft = Offset(cx - r, cy - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    drawArc(theme.accent, -90f, 360f * scanProgress, false, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                    if (isScanning) {
                        val yPos = size.height * laserY
                        drawLine(theme.accent, Offset(0f, yPos), Offset(size.width, yPos), 3.dp.toPx())
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(if (isScanning) "СКАНИРОВАНИЕ: ${(scanProgress * 100).toInt()}%" else "УДЕРЖИВАЙТЕ ДЛЯ ДОСТУПА", color = Color.Gray, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
@Composable
fun AiParticleSphere(isSpeaking: Boolean, theme: JarvisTheme, modifier: Modifier = Modifier) {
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
    Canvas(modifier = modifier) {
        val cx = size.width / 2f; val cy = size.height / 2f; val baseRadius = size.minDimension * 0.36f
        val glowPulse = 1f + voiceActivity * 0.22f * sin(time * 6f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf((if (voiceActivity > 0.3f) theme.accent else theme.primary).copy(alpha = 0.28f + voiceActivity * 0.15f), theme.primary.copy(alpha = 0.12f), Color.Transparent),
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
                voiceActivity > 0.2f && p.isAccent -> lerp(theme.primary, theme.accent, voiceActivity)
                z2 > 0.35f -> lerp(theme.primary, Color.White, 0.45f)
                else -> lerp(theme.primary.copy(alpha = 0.5f), theme.primary, depthAlpha)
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
fun JarvisMainScreen(engine: InferenceEngine, settings: JarvisSettings) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val listState = rememberLazyListState()
    val theme = jarvisThemes[settings.themeIndex.coerceIn(jarvisThemes.indices)]
    val chatFont = if (settings.useMonoFont) FontFamily.Monospace else FontFamily.SansSerif
    var showSettings by remember { mutableStateOf(false) }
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
                instance?.setPitch(settings.ttsPitch)
                instance?.setSpeechRate(settings.ttsRate)
                instance?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { isSpeakingTts = true }
                    override fun onDone(id: String?) { isSpeakingTts = false }
                    @Deprecated("Deprecated") override fun onError(id: String?) { isSpeakingTts = false }
                })
            }
        }
        instance
    }
    LaunchedEffect(settings.ttsRate, settings.ttsPitch) {
        tts?.setSpeechRate(settings.ttsRate)
        tts?.setPitch(settings.ttsPitch)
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
        SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) { isListening = true }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() { isListening = false }
                override fun onError(err: Int) {
                    isListening = false
                    Toast.makeText(context, "Ошибка микрофона: $err", Toast.LENGTH_SHORT).show()
                }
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
    }
    DisposableEffect(Unit) { onDispose { speechRecognizer.destroy() } }
    val startListening = {
        tts?.stop()
        isSpeakingTts = false
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer.startListening(intent)
    }
    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else Toast.makeText(context, "Нужен доступ к микрофону", Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val modelFile = File("/sdcard/Download/model.gguf")
                if (modelFile.exists()) {
                    engine.loadModel(modelFile.absolutePath)
                    engine.setSystemPrompt(settings.sysPrompt)
                    isModelLoaded = true
                    val readyText = "Ядро загружено. Все системы в норме, сэр."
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
    if (showSettings) {
        JarvisSettingsDialog(
            settings = settings,
            onDismiss = {
                settings.save()
                if (isModelLoaded) engine.setSystemPrompt(settings.sysPrompt)
                showSettings = false
            }
        )
    }
    Column(
        modifier = Modifier.fillMaxSize().background(theme.bg)
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(8.dp))
                    .border(1.dp, (if (voiceEnabled) theme.primary else Color.Gray).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .background(theme.cardBg)
                    .clickable {
                        voiceEnabled = !voiceEnabled
                        if (!voiceEnabled) { tts?.stop(); isSpeakingTts = false }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(if (voiceEnabled) "ЗВУК: ВКЛ" else "ЗВУК: ВЫКЛ", color = if (voiceEnabled) theme.primary else Color.Gray, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Row(modifier = Modifier.align(Alignment.TopEnd), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .border(1.dp, theme.primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .background(theme.cardBg)
                        .clickable {
                            tts?.stop(); isSpeakingTts = false
                            messages = listOf(ChatMessage(text = "Память диалога очищена.", isUser = false, isSystem = true))
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("СБРОС", color = theme.primary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .border(1.dp, theme.accent.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                        .background(theme.cardBg)
                        .clickable { showSettings = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("⚙", color = theme.accent, fontSize = 13.sp)
                }
            }
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(Modifier.width(40.dp).height(6.dp).background(theme.accent, RoundedCornerShape(3.dp)))
                    Box(Modifier.width(40.dp).height(6.dp).background(theme.accent, RoundedCornerShape(3.dp)))
                }
                Spacer(Modifier.height(2.dp))
                AiParticleSphere(isSpeaking = isThinking || isSpeakingTts || isListening, theme = theme, modifier = Modifier.size(settings.sphereSize.dp))
                Text(
                    text = when {
                        !isModelLoaded -> "ЗАГРУЗКА ЯДРА..."
                        isListening -> "СЛУШАЮ КОМАНДУ..."
                        isThinking -> "ОБРАБОТКА ДАННЫХ..."
                        isSpeakingTts -> "ГОЛОСОВОЙ ОТВЕТ..."
                        else -> "J.A.R.V.I.S. // ОНЛАЙН"
                    },
                    color = if (isThinking || isListening || isSpeakingTts) theme.accent else theme.primary.copy(alpha = 0.8f),
                    fontSize = 11.sp, fontFamily = FontFamily.Monospace
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
                .border(1.dp, theme.primary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .background(theme.cardBg.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(
                    message = msg,
                    theme = theme,
                    fontSize = settings.fontSize,
                    fontFamily = chatFont,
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
                placeholder = { Text(if (isListening) "Говорите..." else "Команда...", color = Color.Gray, fontSize = settings.fontSize.sp, fontFamily = chatFont) },
                maxLines = 4,
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedContainerColor = theme.cardBg, unfocusedContainerColor = theme.cardBg,
                    focusedBorderColor = theme.primary, unfocusedBorderColor = theme.primary.copy(alpha = 0.45f),
                    cursorColor = theme.primary
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .background(if (isListening) theme.accent else theme.cardBg)
                    .border(1.5.dp, if (isListening) theme.accent else theme.primary.copy(alpha = 0.6f), CircleShape)
                    .clickable(enabled = isModelLoaded && !isThinking) {
                        if (isListening) {
                            speechRecognizer.stopListening()
                            isListening = false
                        } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startListening()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
            ) {
                Text(if (isListening) "■" else "🎤", color = if (isListening) Color.Black else theme.primary, fontSize = 18.sp)
            }
            Spacer(Modifier.width(6.dp))
            val canSend = isModelLoaded && !isThinking && input.isNotBlank()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .background(if (canSend) theme.primary.copy(alpha = 0.25f) else theme.cardBg)
                    .border(1.5.dp, if (canSend) theme.primary else theme.primary.copy(alpha = 0.25f), CircleShape)
                    .clickable(enabled = canSend) { val t = input; input = ""; sendPrompt(t) }
            ) {
                Text("➤", color = if (canSend) theme.primary else Color.Gray, fontSize = 19.sp)
            }
        }
    }
}
@Composable
fun MessageBubble(message: ChatMessage, theme: JarvisTheme, fontSize: Float, fontFamily: FontFamily, onCopy: () -> Unit) {
    val alignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val bubbleShape = if (message.isUser) RoundedCornerShape(16.dp, 4.dp, 16.dp, 16.dp) else RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp)
    val bgColor = if (message.isUser) theme.accent.copy(alpha = 0.14f) else theme.cardBg
    val borderColor = if (message.isUser) theme.accent.copy(alpha = 0.6f) else theme.primary.copy(alpha = 0.5f)
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Column(
            modifier = Modifier.widthIn(max = 310.dp).clip(bubbleShape).background(bgColor)
                .border(1.dp, borderColor, bubbleShape)
                .clickable(enabled = !message.isUser) { onCopy() }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Text(
                text = if (message.isUser) "ВЫ" else "J.A.R.V.I.S.",
                color = if (message.isUser) theme.accent else theme.primary,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(3.dp))
            Text(text = message.text, color = Color(0xFFE8F7FF), fontSize = fontSize.sp, lineHeight = (fontSize + 5).sp, fontFamily = fontFamily)
        }
    }
}
@Composable
fun JarvisSettingsDialog(settings: JarvisSettings, onDismiss: () -> Unit) {
    val theme = jarvisThemes[settings.themeIndex.coerceIn(jarvisThemes.indices)]
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(theme.bg)
                .border(1.5.dp, theme.primary, RoundedCornerShape(18.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("НАСТРОЙКИ HUD J.A.R.V.I.S.", color = theme.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Text("Цветовая схема:", color = Color.LightGray, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            jarvisThemes.forEachIndexed { idx, item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (settings.themeIndex == idx) item.primary.copy(alpha = 0.2f) else theme.cardBg)
                        .border(1.dp, if (settings.themeIndex == idx) item.primary else Color.DarkGray, RoundedCornerShape(10.dp))
                        .clickable { settings.themeIndex = idx }
                        .padding(10.dp)
                ) {
                    Box(Modifier.size(14.dp).background(item.primary, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(14.dp).background(item.accent, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(item.name, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
            Text("Размер ядра пыли: ${settings.sphereSize.toInt()} dp", color = Color.LightGray, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Slider(value = settings.sphereSize, onValueChange = { settings.sphereSize = it }, valueRange = 70f..190f)
            Text("Размер текста: ${settings.fontSize.toInt()} sp", color = Color.LightGray, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Slider(value = settings.fontSize, onValueChange = { settings.fontSize = it }, valueRange = 11f..20f)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Терминальный шрифт", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Switch(checked = settings.useMonoFont, onCheckedChange = { settings.useMonoFont = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Пропускать сканер при входе", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Switch(checked = settings.skipBio, onCheckedChange = { settings.skipBio = it })
            }
            Text("Скорость голоса: ${String.format(Locale.US, "%.2f", settings.ttsRate)}", color = Color.LightGray, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Slider(value = settings.ttsRate, onValueChange = { settings.ttsRate = it }, valueRange = 0.6f..1.6f)
            Text("Тембр голоса: ${String.format(Locale.US, "%.2f", settings.ttsPitch)}", color = Color.LightGray, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Slider(value = settings.ttsPitch, onValueChange = { settings.ttsPitch = it }, valueRange = 0.6f..1.4f)
            Text("Характер / системный промпт:", color = Color.LightGray, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            OutlinedTextField(
                value = settings.sysPrompt,
                onValueChange = { settings.sysPrompt = it },
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = theme.primary, unfocusedBorderColor = Color.Gray),
                modifier = Modifier.fillMaxWidth()
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(theme.primary.copy(alpha = 0.25f))
                    .border(1.dp, theme.primary, RoundedCornerShape(10.dp))
                    .clickable { onDismiss() }
                    .padding(12.dp)
            ) {
                Text("СОХРАНИТЬ И ЗАКРЫТЬ", color = theme.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
