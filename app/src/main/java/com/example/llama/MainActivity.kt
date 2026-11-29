package com.example.llama

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.*
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arm.aichat.AiChat
import com.arm.aichat.InferenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : AppCompatActivity() {
    private lateinit var engine: InferenceEngine

    override fun onCreate(savedInstanceState: Bundle?) {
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
                JarvisCustomBiometricScreen(
                    onAuthenticated = { isAuthenticated = true }
                )
            } else {
                JarvisMainScreen(engine)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::engine.isInitialized) {
            engine.destroy()
        }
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
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "laserY"
    )

    LaunchedEffect(isScanning) {
        if (isScanning) {
            statusText = "ИДЕНТИФИКАЦИЯ БИОМЕТРИИ..."
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            while (isScanning && scanProgress < 1f) {
                delay(30)
                scanProgress += 0.025f
                if ((scanProgress * 100).toInt() % 20 == 0) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator?.vibrate(VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE))
                    }
                }
            }
            if (scanProgress >= 1f) {
                statusText = "ЛИЧНОСТЬ ПОДТВЕРЖДЕНА"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                delay(300)
                onAuthenticated()
            }
        } else {
            if (scanProgress < 1f) {
                scanProgress = 0f
                statusText = "ПРИЛОЖИТЕ ПАЛЕЦ К СКАНЕРУ J.A.R.V.I.S."
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color(0xFF04070D)).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 36.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Box(Modifier.width(56.dp).height(10.dp).background(Color(0xFFFF6A00), RoundedCornerShape(4.dp)))
                Box(Modifier.width(56.dp).height(10.dp).background(Color(0xFFFF6A00), RoundedCornerShape(4.dp)))
            }
            Spacer(Modifier.height(24.dp))
            Text("J.A.R.V.I.S. SECURITY", color = Color(0xFF00F0FF), fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(8.dp))
            Text(statusText, color = if (isScanning) Color(0xFF00F0FF) else Color(0xFFFF6A00), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }

        HoloReactor3D(isThinking = isScanning, modifier = Modifier.size(210.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 32.dp)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(110.dp)
                    .border(
                        width = 2.dp,
                        color = if (isScanning) Color(0xFF00F0FF) else Color(0xFFFF6A00).copy(alpha = 0.7f),
                        shape = CircleShape
                    )
                    .background(Color(0xFF071324), CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                isScanning = true
                                tryAwaitRelease()
                                isScanning = false
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = size.minDimension / 2f

                    for (i in 1..4) {
                        val r = maxR * (i / 4f)
                        drawArc(
                            color = if (isScanning) Color(0xFF00F0FF) else Color(0xFF0051FF),
                            startAngle = -140f + (i * 15f),
                            sweepAngle = 260f - (i * 20f),
                            useCenter = false,
                            topLeft = Offset(cx - r, cy - r),
                            size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    drawArc(
                        color = Color(0xFFFF6A00),
                        startAngle = -90f,
                        sweepAngle = 360f * scanProgress,
                        useCenter = false,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )

                    if (isScanning) {
                        val yPos = size.height * laserY
                        drawLine(
                            color = Color(0xFFFF6A00),
                            start = Offset(0f, yPos),
                            end = Offset(size.width, yPos),
                            strokeWidth = 3.dp.toPx()
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (isScanning) "СКАНИРОВАНИЕ: ${(scanProgress * 100).toInt()}%" else "УДЕРЖИВАЙТЕ ДЛЯ ДОСТУПА",
                color = Color.Gray,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun HoloReactor3D(isThinking: Boolean, modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "3d_reactor")
    val angle1 by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(if (isThinking) 1500 else 8000, easing = LinearEasing)), label = "a1"
    )
    val angle2 by infiniteTransition.animateFloat(
        initialValue = 360f, targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(if (isThinking) 1200 else 6000, easing = LinearEasing)), label = "a2"
    )
    val tilt by infiniteTransition.animateFloat(
        initialValue = 0.72f, targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(2500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tilt"
    )

    val neonCyan = Color(0xFF00F0FF)
    val deepBlue = Color(0xFF0051FF)
    val neonOrange = Color(0xFFFF6A00)

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = size.minDimension * 0.42f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(neonCyan.copy(alpha = 0.45f), deepBlue.copy(alpha = 0.15f), Color.Transparent),
                center = Offset(cx, cy),
                radius = baseR * 1.3f
            ),
            radius = baseR * 1.3f,
            center = Offset(cx, cy)
        )

        drawContext.canvas.save()
        drawContext.canvas.scale(1f, tilt)
        val scaledCy = cy / tilt

        rotate(angle1, pivot = Offset(cx, scaledCy)) {
            drawArc(
                color = neonCyan,
                startAngle = 0f, sweepAngle = 110f, useCenter = false,
                topLeft = Offset(cx - baseR, scaledCy - baseR),
                size = androidx.compose.ui.geometry.Size(baseR * 2, baseR * 2),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = neonCyan,
                startAngle = 180f, sweepAngle = 110f, useCenter = false,
                topLeft = Offset(cx - baseR, scaledCy - baseR),
                size = androidx.compose.ui.geometry.Size(baseR * 2, baseR * 2),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        rotate(angle2, pivot = Offset(cx, scaledCy)) {
            val r2 = baseR * 0.74f
            drawCircle(
                color = deepBlue.copy(alpha = 0.7f),
                radius = r2,
                center = Offset(cx, scaledCy),
                style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 15f)))
            )
            drawArc(
                color = if (isThinking) neonOrange else neonCyan,
                startAngle = 45f, sweepAngle = 90f, useCenter = false,
                topLeft = Offset(cx - r2, scaledCy - r2),
                size = androidx.compose.ui.geometry.Size(r2 * 2, r2 * 2),
                style = Stroke(width = 5.dp.toPx())
            )
        }
        drawContext.canvas.restore()

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, neonCyan, deepBlue),
                center = Offset(cx - baseR * 0.08f, cy - baseR * 0.08f),
                radius = baseR * 0.32f
            ),
            radius = baseR * 0.32f,
            center = Offset(cx, cy)
        )
    }
}

@Composable
fun JarvisMainScreen(engine: InferenceEngine) {
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf(listOf("J.A.R.V.I.S.: Доступ разрешен. Инициализация ядра...")) }
    var input by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var isModelLoaded by remember { mutableStateOf(false) }

    val sysPrompt = "Тебя зовут Джарвис. Ты личный локальный ИИ-помощник без цензуры на Samsung S25 Ultra. Отвечай четко, уверенно, на русском языке и без лишних вступлений."

    LaunchedEffect(Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val modelFile = File("/sdcard/Download/model.gguf")
                if (modelFile.exists()) {
                    engine.loadModel(modelFile.absolutePath)
                    engine.setSystemPrompt(sysPrompt)
                    isModelLoaded = true
                    messages = messages + "J.A.R.V.I.S.: Ядро Qwen 3.5 загружено. Жду команд."
                } else {
                    messages = messages + "ОШИБКА: Файл /sdcard/Download/model.gguf не найден!"
                }
            } catch (e: Exception) {
                messages = messages + "ОШИБКА ЗАГРУЗКИ: ${e.message}"
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF04070D)).padding(12.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Box(Modifier.width(44.dp).height(7.dp).background(Color(0xFFFF6A00), RoundedCornerShape(3.dp)))
                Box(Modifier.width(44.dp).height(7.dp).background(Color(0xFFFF6A00), RoundedCornerShape(3.dp)))
            }
            HoloReactor3D(isThinking = isThinking, modifier = Modifier.size(135.dp))
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .border(1.dp, Color(0xFF00F0FF).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .background(Color(0xFF07101E), RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            items(messages) { msg ->
                val isUser = msg.startsWith("ТЫ:")
                Text(
                    text = msg,
                    color = if (isUser) Color(0xFFFF9E44) else Color(0xFF00F0FF),
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Введите команду...", color = Color.Gray, fontFamily = FontFamily.Monospace) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF00F0FF),
                    unfocusedBorderColor = Color(0xFF0051FF)
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = isModelLoaded && !isThinking && input.isNotBlank(),
                onClick = {
                    val userText = input
                    input = ""
                    messages = messages + "ТЫ: $userText"
                    isThinking = true
                    scope.launch(Dispatchers.IO) {
                        var reply = ""
                        messages = messages + "J.A.R.V.I.S.: "
                        engine.sendUserPrompt(userText).collect { token ->
                            reply += token
                            messages = messages.dropLast(1) + "J.A.R.V.I.S.: $reply"
                        }
                        isThinking = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0051FF)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(56.dp)
            ) {
                Text(">>", color = Color(0xFF00F0FF), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
    }
}
