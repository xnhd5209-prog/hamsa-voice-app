package com.hamsa.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("ar"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsReady) {
                    tts?.setLanguage(Locale.getDefault())
                    ttsReady = true
                }
            }
        }

        setContent {
            val colors = darkColorScheme(
                primary = Color(0xFF10B981),
                secondary = Color(0xFF38BDF8),
                background = Color(0xFF070B19),
                surface = Color(0xFF111827),
                onPrimary = Color.Black,
                onBackground = Color(0xFFF8FAFC),
                onSurface = Color(0xFFF8FAFC)
            )
            MaterialTheme(colorScheme = colors) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HamsaScreen(
                        onSpeak = { text, muted ->
                            if (!muted && ttsReady) {
                                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hamsa_tts")
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HamsaScreen(
    onSpeak: (String, Boolean) -> Unit
) {
    val context = LocalContext.current

    val macros = remember {
        mutableStateListOf<VoiceMacro>().apply {
            addAll(MacroRepository.defaultMacros())
            addAll(MacroRepository.loadCustomMacros(context))
        }
    }
    val logs = remember { mutableStateListOf<ExecutionLogItem>() }

    var isListening by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var recognizedText by remember { mutableStateOf("اضغط على الميكروفون وقل أمراً مثل: «وضع التركيز» أو «صور»") }
    var manualInput by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }

    var timerSecondsRemaining by remember { mutableIntStateOf(0) }
    var logCounter by remember { mutableLongStateOf(1L) }

    LaunchedEffect(timerSecondsRemaining) {
        if (timerSecondsRemaining > 0) {
            delay(1000L)
            timerSecondsRemaining -= 1
            if (timerSecondsRemaining == 0) {
                onSpeak("انتهى وقت المؤقت", isMuted)
            }
        }
    }

    fun addLog(title: String, detail: String, success: Boolean) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        logs.add(0, ExecutionLogItem(logCounter++, title, detail, success, ts))
        if (logs.size > 30) logs.removeAt(logs.lastIndex)
    }

    val executor = remember(isMuted) {
        DeviceActionExecutor(
            context = context,
            onStartTimer = { mins -> timerSecondsRemaining = mins * 60 },
            onSpeak = { msg -> onSpeak(msg, isMuted) }
        )
    }

    fun runSteps(title: String, steps: List<MacroStep>) {
        addLog("بدء: $title", "تنفيذ ${steps.size} خطوة", true)
        steps.forEach { step ->
            val result = executor.executeStep(step)
            addLog(step.type.labelAr, result.messageAr, result.success)
        }
    }

    fun handleCommand(raw: String) {
        recognizedText = raw
        when (val match = VoiceCommandProcessor.matchCommand(raw, macros)) {
            is VoiceCommandProcessor.MatchResult.MacroMatch -> {
                runSteps(match.macro.name, match.macro.steps)
            }
            is VoiceCommandProcessor.MatchResult.DirectSteps -> {
                runSteps(match.title, match.steps)
            }
            is VoiceCommandProcessor.MatchResult.Unmatched -> {
                val msg = "لم أفهم الأمر «${match.rawText}». جرب: وضع التركيز، صور، شغل الفلاش، العب، أو أضف ماكرو جديد."
                addLog("أمر غير معروف", msg, false)
                onSpeak("لم أفهم الأمر، حاول مرة أخرى", isMuted)
            }
        }
    }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else null
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                recognizedText = "جاري الاستماع..."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }
            override fun onError(error: Int) {
                isListening = false
                recognizedText = "لم أتمكن من سماعك بوضوح، اضغط وجرب مجدداً"
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val top = matches?.firstOrNull()
                if (!top.isNullOrBlank()) {
                    handleCommand(top)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    recognizedText = partial
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    fun startListening() {
        if (speechRecognizer == null) {
            recognizedText = "خدمة التعرّف الصوتي غير متوفرة على هذا الجهاز — يمكنك كتابة الأمر بالأسفل"
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer.startListening(intent)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            recognizedText = "يرجى منح صلاحية الميكروفون لاستخدام الأوامر الصوتية"
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF070B19)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF10B981), Color(0xFF0EA5E9))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.Black
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "همسة",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                "منفّذ الأوامر الصوتية المركّبة",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                    IconButton(onClick = { isMuted = !isMuted }) {
                        Icon(
                            imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = "كتم الصوت",
                            tint = if (isMuted) Color(0xFF64748B) else Color(0xFF10B981)
                        )
                    }
                }
            }

            // Active Timer Banner
            item {
                AnimatedVisibility(visible = timerSecondsRemaining > 0) {
                    val mins = timerSecondsRemaining / 60
                    val secs = timerSecondsRemaining % 60
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF064E3B))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = Color(0xFF34D399))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "مؤقت التركيز: %02d:%02d".format(mins, secs),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(
                            onClick = { timerSecondsRemaining = 0 },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "إيقاف", tint = Color(0xFFA7F3D0))
                        }
                    }
                }
            }

            // Pulsing Voice Orb
            item {
                val transition = rememberInfiniteTransition(label = "orb")
                val pulse by transition.animateFloat(
                    initialValue = 1f,
                    targetValue = if (isListening) 1.18f else 1.04f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pulse"
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0F172A), Color(0xFF0B132B))
                            )
                        )
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .scale(pulse)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    if (isListening) {
                                        listOf(Color(0xFFEF4444), Color(0xFF991B1B))
                                    } else {
                                        listOf(Color(0xFF10B981), Color(0xFF047857))
                                    }
                                )
                            )
                            .clickable {
                                if (isListening) {
                                    speechRecognizer?.stopListening()
                                    isListening = false
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) startListening()
                                    else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "تحدث",
                            tint = Color.White,
                            modifier = Modifier.size(46.dp)
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = recognizedText,
                        color = Color(0xFFE2E8F0),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = manualInput,
                            onValueChange = { manualInput = it },
                            placeholder = { Text("أو اكتب الأمر هنا (مثلاً: صور، فلاش، وضع التركيز)", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF10B981),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            )
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (manualInput.isNotBlank()) {
                                    handleCommand(manualInput)
                                    manualInput = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF10B981))
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = "تنفيذ", tint = Color.Black)
                        }
                    }
                }
            }

            // Quick single-word chips
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("صور", "شغل الفلاش", "اطفئ الفلاش", "العب", "مؤقت 5 دقائق").forEach { quick ->
                        FilterChip(
                            selected = false,
                            onClick = { handleCommand(quick) },
                            label = { Text(quick, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Macros Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "الأوامر المركّبة (Macros)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    TextButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ماكرو جديد")
                    }
                }
            }

            // Macro Cards Carousel
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(macros, key = { it.id }) { macro ->
                        Column(
                            modifier = Modifier
                                .width(210.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF111827))
                                .border(1.dp, Color(0xFF1F2937), RoundedCornerShape(18.dp))
                                .clickable { runSteps(macro.name, macro.steps) }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    macro.name,
                                    color = Color(0xFF34D399),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (macro.isCustom) {
                                    IconButton(
                                        onClick = {
                                            macros.remove(macro)
                                            MacroRepository.saveCustomMacros(context, macros)
                                        },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "حذف",
                                            tint = Color(0xFFF87171),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = "تشغيل",
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                macro.description,
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${macro.steps.size} خطوات • قل: «${macro.triggers.firstOrNull().orEmpty()}»",
                                color = Color(0xFF64748B),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Execution Log
            item {
                Text(
                    "سجل التنفيذ",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            if (logs.isEmpty()) {
                item {
                    Text(
                        "لم يتم تنفيذ أي أمر بعد. اضغط على أي بطاقة أو تحدث مع همسة!",
                        color = Color(0xFF64748B),
                        fontSize = 13.sp
                    )
                }
            } else {
                items(logs, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0F172A))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (item.success) Color(0xFF10B981) else Color(0xFFF87171),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(item.detail, color = Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                        Text(item.timestamp, color = Color(0xFF475569), fontSize = 11.sp)
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateMacroDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { newMacro ->
                macros.add(newMacro)
                MacroRepository.saveCustomMacros(context, macros)
                showCreateDialog = false
            }
        )
    }
}

@Composable
fun CreateMacroDialog(
    onDismiss: () -> Unit,
    onSave: (VoiceMacro) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf("") }
    val selectedActions = remember { mutableStateListOf<MacroActionType>() }

    val availableActions = listOf(
        MacroActionType.FLASHLIGHT_ON,
        MacroActionType.FLASHLIGHT_OFF,
        MacroActionType.OPEN_CAMERA,
        MacroActionType.SILENT_MODE,
        MacroActionType.NORMAL_MODE,
        MacroActionType.START_TIMER,
        MacroActionType.OPEN_MAPS,
        MacroActionType.OPEN_GAME
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إنشاء أمر صوتي مركّب", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الماكرو (مثلاً: وضع الدراسة)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = trigger,
                    onValueChange = { trigger = it },
                    label = { Text("الكلمة الصوتية للتفعيل") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("اختر الخطوات التي ستُنفّذ معاً:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                availableActions.forEach { action ->
                    val checked = selectedActions.contains(action)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) selectedActions.remove(action)
                                else selectedActions.add(action)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                if (it) selectedActions.add(action) else selectedActions.remove(action)
                            }
                        )
                        Text(action.labelAr, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && trigger.isNotBlank() && selectedActions.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                onClick = {
                    val steps = selectedActions.map {
                        if (it == MacroActionType.START_TIMER) MacroStep(it, "15")
                        else MacroStep(it)
                    }
                    onSave(
                        VoiceMacro(
                            id = "custom_${System.currentTimeMillis()}",
                            name = name.trim(),
                            triggers = listOf(trigger.trim()),
                            description = steps.joinToString(" + ") { it.type.labelAr },
                            steps = steps,
                            isCustom = true
                        )
                    )
                }
            ) {
                Text("حفظ", color = Color.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
