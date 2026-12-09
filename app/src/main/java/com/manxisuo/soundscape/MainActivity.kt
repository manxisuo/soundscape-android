package com.manxisuo.soundscape

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.manxisuo.soundscape.audio.AudioFrame
import com.manxisuo.soundscape.audio.AudioVisualState
import com.manxisuo.soundscape.audio.PlaybackCaptureService
import com.manxisuo.soundscape.poetry.LlmSettings
import com.manxisuo.soundscape.poetry.PoemStyle
import com.manxisuo.soundscape.poetry.PoemWriter
import com.manxisuo.soundscape.poetry.summarizeSound
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private val projectionManager by lazy {
        getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme {
                var showAudioPermissionInfo by remember { mutableStateOf(false) }
                var pendingMicrophoneCapture by remember { mutableStateOf(false) }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    if (result.resultCode == RESULT_OK && result.data != null) {
                        val service = Intent(this, PlaybackCaptureService::class.java)
                            .setAction(PlaybackCaptureService.ACTION_START)
                            .putExtra(PlaybackCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                            .putExtra(PlaybackCaptureService.EXTRA_RESULT_DATA, result.data)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ContextCompat.startForegroundService(this, service)
                        else startService(service)
                    }
                }
                val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) {
                        if (pendingMicrophoneCapture) {
                            val service = Intent(this, PlaybackCaptureService::class.java).setAction(PlaybackCaptureService.ACTION_START_MICROPHONE)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ContextCompat.startForegroundService(this, service) else startService(service)
                        } else {
                            launcher.launch(projectionManager.createScreenCaptureIntent())
                        }
                    }
                }
                SoundscapeScreen(
                    onStart = { useMicrophone ->
                        pendingMicrophoneCapture = useMicrophone
                        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            if (useMicrophone) {
                                val service = Intent(this, PlaybackCaptureService::class.java).setAction(PlaybackCaptureService.ACTION_START_MICROPHONE)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ContextCompat.startForegroundService(this, service) else startService(service)
                            } else {
                                launcher.launch(projectionManager.createScreenCaptureIntent())
                            }
                        } else showAudioPermissionInfo = true
                    },
                    onStop = {
                        startService(Intent(this, PlaybackCaptureService::class.java).setAction(PlaybackCaptureService.ACTION_STOP))
                    }
                )
                if (showAudioPermissionInfo) {
                    AlertDialog(
                        onDismissRequest = { showAudioPermissionInfo = false },
                        title = { Text(if (pendingMicrophoneCapture) "允许使用话筒" else "允许感应系统播放音频") },
                        text = { Text(if (pendingMicrophoneCapture) "声屿会在你开启感应时实时分析话筒输入，只提取音量、频段和节奏等特征用于画面与诗句，不保存或上传原始录音。感应期间状态栏会显示前台服务通知。" else "Android 将请求录音权限和系统音频捕获授权，以读取符合条件的应用播放流。声屿只分析本机音频特征，不保存或上传声音。") },
                        confirmButton = {
                            TextButton(onClick = {
                                showAudioPermissionInfo = false
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }) { Text("继续") }
                        },
                        dismissButton = { TextButton(onClick = { showAudioPermissionInfo = false }) { Text("取消") } }
                    )
                }
            }
        }
    }
}

private val midnight = Color(0xFF0A0C17)
private val ivory = Color(0xFFF4F0E8)
private val muted = Color(0xFFA7A9B8)
private val teal = Color(0xFF8BE4D0)

private enum class SoundScene(
    val label: String,
    val glyph: String,
    val headline: String,
    val description: String,
) {
    FOREST("声种森林", "❋", "一颗声音的种子", "低音扎根 · 中频生长 · 高频开花"),
    GRAVITY("引力花园", "✦", "听见轨道的回响", "低音弯曲引力 · 节拍荡开星环"),
    DEEP_SEA("深海群落", "◉", "深海正在苏醒", "节奏推开声呐 · 高频点亮浮游生灵"),
    NIGHT_TIDE("夜海", "≈", "把听见的，变成风景", "低音化作潮汐 · 高频散作星尘"),
    METEOR("流星掠境", "☄", "长夜有星火", "低音燃起彗尾 · 节拍震荡星尘"),
    RAIN_POND("雨落池塘", "◌", "听雨入池", "低音加深雨幕 · 节拍荡开涟漪"),
    RUNNER("逐音奔跑", "➤", "向前，再向前", "低音推动步伐 · 节拍触发跃起"),
    FIREWORKS("烟花夜幕", "✺", "把节拍点成烟火", "低音托起焰心 · 节拍引爆星火"),
}

private enum class LlmDebugOutcome(val label: String) {
    NOT_SENT("未调用模型"),
    PENDING("请求中"),
    SUCCESS("成功"),
    TIMEOUT("超时"),
    ERROR("失败"),
    CANCELED("已取消"),
}

private data class LlmDebugEntry(
    val id: String,
    val timeMillis: Long,
    val outcome: LlmDebugOutcome,
    val model: String,
    val sampleInfo: String,
    val durationMillis: Long? = null,
    val detail: String,
)

private val sceneSaver = Saver<SoundScene, String>(
    save = { it.name },
    restore = { runCatching { SoundScene.valueOf(it) }.getOrDefault(SoundScene.FOREST) },
)

@Composable
private fun SoundscapeScreen(onStart: (Boolean) -> Unit, onStop: () -> Unit) {
    var selectedScene by rememberSaveable(stateSaver = sceneSaver) { mutableStateOf(SoundScene.FOREST) }
    var useMicrophone by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val llmSettings = remember(context) { LlmSettings(context) }
    var hasLlmKey by remember { mutableStateOf(llmSettings.hasApiKey()) }
    var showLlmSettings by remember { mutableStateOf(false) }
    var apiBaseUrl by remember { mutableStateOf(llmSettings.baseUrl) }
    var apiModel by remember { mutableStateOf(llmSettings.model) }
    var poemStyle by remember { mutableStateOf(llmSettings.poemStyle) }
    var activePoemStyle by remember { mutableStateOf(llmSettings.poemStyle) }
    var minimumAudioLevel by remember { mutableStateOf(llmSettings.minimumAudioLevel) }
    var activeMinimumAudioLevel by remember { mutableStateOf(llmSettings.minimumAudioLevel) }
    var visualSmoothing by remember { mutableStateOf(llmSettings.visualSmoothing) }
    var poemStyleMenuExpanded by remember { mutableStateOf(false) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var poem by rememberSaveable { mutableStateOf("") }
    var poemStatus by rememberSaveable { mutableStateOf("开始感应后，声音会写成诗") }
    var previousPoem by rememberSaveable { mutableStateOf("") }
    var showLlmDebug by remember { mutableStateOf(false) }
    val captureActive by remember {
        AudioVisualState.frames.map { it.active }.distinctUntilChanged()
    }.collectAsState(initial = AudioVisualState.frames.value.active)
    val llmDebugEntries = remember { mutableStateListOf<LlmDebugEntry>() }
    val recordDebugEntry: (LlmDebugEntry) -> Unit = { entry ->
        val index = llmDebugEntries.indexOfFirst { it.id == entry.id }
        if (index >= 0) llmDebugEntries[index] = entry else llmDebugEntries.add(0, entry)
        while (llmDebugEntries.size > 100) llmDebugEntries.removeAt(llmDebugEntries.lastIndex)
    }

    LaunchedEffect(visualSmoothing) {
        AudioVisualState.setResponseSmoothing(visualSmoothing)
    }

    val reloadSettings = {
        apiBaseUrl = llmSettings.baseUrl
        apiModel = llmSettings.model
        poemStyle = llmSettings.poemStyle
        minimumAudioLevel = llmSettings.minimumAudioLevel
        visualSmoothing = llmSettings.visualSmoothing
        apiKeyDraft = ""
        poemStyleMenuExpanded = false
    }

    LaunchedEffect(captureActive, hasLlmKey, apiBaseUrl, apiModel, activePoemStyle, activeMinimumAudioLevel) {
        if (!captureActive) {
            poemStatus = if (hasLlmKey) "开始感应后，声音会写成诗" else "配置 LLM 后，让声音成为诗句"
            return@LaunchedEffect
        }
        if (!hasLlmKey) {
            poemStatus = "先配置 LLM 接口，声音特征只在本机分析"
            return@LaunchedEffect
        }
        while (isActive) {
            poemStatus = "聆听这一段声音…"
            val segment = mutableListOf<AudioFrame>()
            var activeFrameCount = 0
            var peakLevel = 0f
            var peakBeat = 0f
            AudioVisualState.takeInterval()
            repeat(15) {
                delay(1_000)
                val interval = AudioVisualState.takeInterval()
                if (interval.frames <= 0) return@repeat
                activeFrameCount++
                peakLevel = maxOf(peakLevel, interval.peakLevel)
                peakBeat = maxOf(peakBeat, interval.beat)
                if (interval.peakLevel >= activeMinimumAudioLevel) {
                    segment += AudioFrame(true, interval.level, interval.bass, interval.body, interval.air, interval.beat)
                }
            }
            val sampleInfo = "有效采样 ${segment.size}/15 · 活跃秒 $activeFrameCount/15 · 响度峰值 ${"%.4f".format(Locale.US, peakLevel)} · 节拍峰值 ${"%.2f".format(Locale.US, peakBeat)} · 阈值 ${"%.4f".format(Locale.US, activeMinimumAudioLevel)}"
            if (segment.size < 6) {
                poemStatus = "等待可捕获的音乐或视频声音…"
                recordDebugEntry(
                    LlmDebugEntry(
                        id = UUID.randomUUID().toString(),
                        timeMillis = System.currentTimeMillis(),
                        outcome = LlmDebugOutcome.NOT_SENT,
                        model = apiModel,
                        sampleInfo = sampleInfo,
                        detail = "本轮有声音的秒数不足 6，没有发起模型请求。",
                    ),
                )
                continue
            }
            val summary = summarizeSound(segment)
            poemStatus = "正在把声音写成诗…"
            val callId = UUID.randomUUID().toString()
            val callStartedAt = System.currentTimeMillis()
            val pendingEntry = LlmDebugEntry(
                id = callId,
                timeMillis = callStartedAt,
                outcome = LlmDebugOutcome.PENDING,
                model = apiModel,
                sampleInfo = sampleInfo,
                detail = "等待模型响应…",
            )
            recordDebugEntry(pendingEntry)
            try {
                val generatedPoem = PoemWriter.write(
                    apiBaseUrl,
                    llmSettings.readApiKey() ?: error("本机密钥无法解密，请重新保存"),
                    apiModel,
                    summary,
                    previousPoem,
                    activePoemStyle,
                )
                poem = generatedPoem
                previousPoem = poem
                poemStatus = "根据最近 15 秒的声音特征生成"
                recordDebugEntry(
                    pendingEntry.copy(
                        outcome = LlmDebugOutcome.SUCCESS,
                        durationMillis = System.currentTimeMillis() - callStartedAt,
                        detail = generatedPoem,
                    ),
                )
            } catch (error: CancellationException) {
                recordDebugEntry(
                    pendingEntry.copy(
                        outcome = LlmDebugOutcome.CANCELED,
                        durationMillis = System.currentTimeMillis() - callStartedAt,
                        detail = "请求被取消。",
                    ),
                )
                throw error
            } catch (error: SocketTimeoutException) {
                poemStatus = "生成超时：模型未在规定时间内响应"
                recordDebugEntry(
                    pendingEntry.copy(
                        outcome = LlmDebugOutcome.TIMEOUT,
                        durationMillis = System.currentTimeMillis() - callStartedAt,
                        detail = "请求超时：${error.message.orEmpty().ifBlank { "连接或读取模型响应超时" }}",
                    ),
                )
            } catch (error: Exception) {
                poemStatus = "生成失败：${error.message.orEmpty().take(70)}"
                recordDebugEntry(
                    pendingEntry.copy(
                        outcome = LlmDebugOutcome.ERROR,
                        durationMillis = System.currentTimeMillis() - callStartedAt,
                        detail = error.message.orEmpty().ifBlank { error.javaClass.simpleName },
                    ),
                )
            }
        }
    }
    Box(Modifier.fillMaxSize().background(midnight)) {
        SoundCanvas(selectedScene, Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 25.dp, vertical = 25.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0x1FFFFFFF)), contentAlignment = Alignment.Center) {
                    Text("✳", color = teal, fontSize = 19.sp)
                }
                Column(Modifier.padding(start = 11.dp)) {
                    Text("声屿", color = ivory, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Text("S O U N D S C A P E", color = muted.copy(alpha = .68f), fontSize = 8.sp, letterSpacing = 1.8.sp)
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (captureActive) "● 正在感应" else "场景 · ${selectedScene.ordinal + 1}", color = if (captureActive) teal else muted.copy(alpha = .78f), fontSize = 11.sp, letterSpacing = .5.sp)
                    Text(
                        if (hasLlmKey) "LLM 设置" else "配置 LLM",
                        color = if (hasLlmKey) muted else teal,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { reloadSettings(); showLlmSettings = true }.padding(top = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            SceneSelector(selectedScene) { selectedScene = it }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(false to "系统播放", true to "话筒输入").forEach { (microphone, label) ->
                    Surface(
                        modifier = Modifier.clickable(enabled = !captureActive) { useMicrophone = microphone },
                        shape = RoundedCornerShape(18.dp),
                        color = if (useMicrophone == microphone) Color(0xFF203A3A) else Color(0x3325283A),
                    ) {
                        Text(label, color = if (useMicrophone == microphone) teal else muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp))
                    }
                }
            }
            Spacer(Modifier.weight(.55f))
            PoemPanel(poem, poemStatus, hasLlmKey, onConfigure = { reloadSettings(); showLlmSettings = true })
            Spacer(Modifier.weight(.55f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(if (captureActive) "声音正在塑造" else selectedScene.headline, color = ivory, fontSize = 26.sp, fontWeight = FontWeight.Light, letterSpacing = 1.2.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                if (captureActive) {
                    QuietOrSceneLine(selectedScene.description)
                } else {
                    Text(selectedScene.description, color = muted, fontSize = 13.sp, letterSpacing = .5.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(23.dp))
                if (captureActive) {
                    BandRow()
                } else {
                    Text(if (useMicrophone) "使用话筒实时感应环境声音" else "感应设备内播放的音乐或视频声音", color = muted.copy(alpha = .74f), fontSize = 11.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(25.dp))
                Button(
                    onClick = if (captureActive) onStop else { { onStart(useMicrophone) } },
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (captureActive) Color(0xFF25283A) else Color(0xFFD4F2E8), contentColor = if (captureActive) ivory else Color(0xFF12221F)),
                    modifier = Modifier.fillMaxWidth(.70f).height(54.dp).shadow(if (captureActive) 0.dp else 14.dp, RoundedCornerShape(28.dp), ambientColor = teal.copy(alpha = .18f), spotColor = teal.copy(alpha = .18f))
                ) {
                    Text(if (captureActive) "结束聆听" else "开始感应", fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
                }
                Spacer(Modifier.height(14.dp))
                Text(if (captureActive) "由系统安全授权 · 随时可以停止" else "戴上耳机，或播放一段喜欢的音乐", color = muted.copy(alpha = .72f), fontSize = 11.sp)
            }
        }
    }
    if (showLlmSettings) {
        AlertDialog(
            onDismissRequest = {
                reloadSettings()
                showLlmSettings = false
            },
            title = { Text("配置诗句生成") },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("启用后聆听期间每 15 秒请求一次。只发送音频特征摘要，不发送原始声音；模型调用会产生费用。接口需兼容 OpenAI Chat Completions，并使用 HTTPS。", fontSize = 12.sp, color = muted)
                    TextButton(onClick = {
                        reloadSettings()
                        showLlmSettings = false
                        showLlmDebug = true
                    }) { Text("打开临时调用调试界面") }
                    OutlinedTextField(value = apiBaseUrl, onValueChange = { apiBaseUrl = it }, label = { Text("接口地址（不含 /chat/completions）") }, singleLine = true)
                    OutlinedTextField(value = apiModel, onValueChange = { apiModel = it }, label = { Text("模型") }, singleLine = true)
                    Text("诗体", color = muted, fontSize = 12.sp)
                    Box {
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { poemStyleMenuExpanded = true },
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF25283A),
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(poemStyle.label, color = ivory, fontSize = 14.sp)
                                Spacer(Modifier.weight(1f))
                                Text("⌄", color = muted, fontSize = 16.sp)
                            }
                        }
                        DropdownMenu(expanded = poemStyleMenuExpanded, onDismissRequest = { poemStyleMenuExpanded = false }) {
                            PoemStyle.values().forEach { style ->
                                DropdownMenuItem(
                                    text = { Text(if (style == poemStyle) "✓  ${style.label}" else style.label) },
                                    onClick = {
                                        poemStyle = style
                                        poemStyleMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("声音触发阈值", color = muted, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text("${"%.4f".format(java.util.Locale.US, minimumAudioLevel)}", color = ivory, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                    Slider(
                        value = minimumAudioLevel,
                        onValueChange = { minimumAudioLevel = it },
                        valueRange = LlmSettings.MIN_AUDIO_LEVEL_RANGE,
                    )
                    Text("调低后较轻的声音也可能触发生成；调高可减少安静片段的生成。范围 0.0001–0.0200。", fontSize = 11.sp, color = muted)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("画面响应平滑", color = muted, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text(if (visualSmoothing < .34f) "灵敏" else if (visualSmoothing < .67f) "均衡" else "舒缓", color = ivory, fontSize = 12.sp)
                    }
                    Slider(
                        value = visualSmoothing,
                        onValueChange = { visualSmoothing = it },
                        valueRange = 0f..1f,
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text("快速跟随", color = muted, fontSize = 10.sp)
                        Spacer(Modifier.weight(1f))
                        Text("更平缓", color = muted, fontSize = 10.sp)
                    }
                    Text("向左更快跟随声音；向右让色彩、形态和能量变化更平缓。节拍冲击仍会快速响应。仅影响画面，不改变诗歌触发和调试采样。", fontSize = 11.sp, color = muted)
                    OutlinedTextField(value = apiKeyDraft, onValueChange = { apiKeyDraft = it }, label = { Text(if (hasLlmKey) "API Key（留空保留已保存密钥）" else "API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    if (hasLlmKey) {
                        Text("密钥已使用 Android Keystore 加密保存在本机。", fontSize = 11.sp, color = muted)
                        Text("清除本机密钥", color = Color(0xFFE5A9A9), fontSize = 12.sp, modifier = Modifier.clickable {
                            llmSettings.saveApiKey("")
                            hasLlmKey = false
                            apiKeyDraft = ""
                        }.padding(vertical = 4.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    llmSettings.baseUrl = apiBaseUrl
                    llmSettings.model = apiModel
                    llmSettings.poemStyle = poemStyle
                    activePoemStyle = poemStyle
                    llmSettings.minimumAudioLevel = minimumAudioLevel
                    activeMinimumAudioLevel = minimumAudioLevel
                    llmSettings.visualSmoothing = visualSmoothing
                    AudioVisualState.setResponseSmoothing(visualSmoothing)
                    if (apiKeyDraft.isNotBlank()) llmSettings.saveApiKey(apiKeyDraft)
                    hasLlmKey = llmSettings.hasApiKey()
                    apiKeyDraft = ""
                    showLlmSettings = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = {
                    reloadSettings()
                    showLlmSettings = false
                }) { Text("取消") }
            }
        )
    }
    if (showLlmDebug) {
        LlmDebugDialog(
            entries = llmDebugEntries,
            onDismiss = { showLlmDebug = false },
            onClear = { llmDebugEntries.clear() },
        )
    }
}

@Composable
private fun LlmDebugDialog(
    entries: List<LlmDebugEntry>,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    val requestCount = entries.count { it.outcome != LlmDebugOutcome.NOT_SENT }
    val successCount = entries.count { it.outcome == LlmDebugOutcome.SUCCESS }
    val timeoutCount = entries.count { it.outcome == LlmDebugOutcome.TIMEOUT }
    val errorCount = entries.count { it.outcome == LlmDebugOutcome.ERROR }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF101426),
        ) {
            Column(Modifier.fillMaxSize().padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("LLM 调用调试", color = ivory, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                        Text("临时定位界面 · 最多保留最近 100 条记录", color = muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                Text("记录 ${entries.size} 条 · 已请求 $requestCount 次 · 成功 $successCount · 超时 $timeoutCount · 失败 $errorCount", color = teal, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
                if (entries.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("还没有记录。开始聆听后，这里会显示每轮采样情况和模型调用结果。", color = muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                } else {
                    Column(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        entries.forEach { entry ->
                            val outcomeColor = when (entry.outcome) {
                                LlmDebugOutcome.SUCCESS -> teal
                                LlmDebugOutcome.PENDING -> Color(0xFFFFD27A)
                                LlmDebugOutcome.TIMEOUT, LlmDebugOutcome.ERROR -> Color(0xFFFF9999)
                                LlmDebugOutcome.NOT_SENT, LlmDebugOutcome.CANCELED -> muted
                            }
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1A2230)).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(entry.outcome.label, color = outcomeColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Spacer(Modifier.weight(1f))
                                    Text(SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(entry.timeMillis)), color = muted, fontSize = 11.sp)
                                }
                                Text("模型：${entry.model} · ${entry.sampleInfo}", color = muted, fontSize = 10.sp)
                                entry.durationMillis?.let {
                                    Text("耗时：${it} ms", color = muted, fontSize = 10.sp)
                                }
                                SelectionContainer {
                                    Text(entry.detail, color = ivory, fontSize = 13.sp, lineHeight = 19.sp)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClear, enabled = entries.isNotEmpty()) { Text("清空记录") }
                }
            }
        }
    }
}

@Composable
private fun PoemPanel(poem: String, status: String, configured: Boolean, onConfigure: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0x241A2230)).padding(horizontal = 22.dp, vertical = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("SOUND · POEM", color = teal.copy(alpha = .78f), fontSize = 9.sp, letterSpacing = 2.4.sp)
        Spacer(Modifier.height(8.dp))
        androidx.compose.animation.Crossfade(targetState = poem, label = "poem transition") { text ->
            Text(
                text.ifBlank { status },
                color = if (text.isBlank()) muted.copy(alpha = if (configured) .82f else .95f) else ivory,
                fontSize = if (text.isBlank()) 11.sp else 16.sp,
                lineHeight = 25.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().then(if (!configured) Modifier.clickable(onClick = onConfigure) else Modifier)
            )
        }
        if (poem.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(status, color = muted.copy(alpha = .62f), fontSize = 9.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SceneSelector(selected: SoundScene, onSelect: (SoundScene) -> Unit) {
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SoundScene.entries.forEach { scene ->
                val active = scene == selected
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                        .background(if (active) Color(0x333BE0C0) else Color(0x16FFFFFF))
                        .clickable { onSelect(scene) }
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(scene.glyph, color = if (active) teal else muted, fontSize = 13.sp)
                    Text(scene.label, color = if (active) ivory else muted, fontSize = 11.sp, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal)
                }
            }
        }
        if (scrollState.maxValue > scrollState.value) {
            Text(
                "▸",
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 2.dp),
                color = muted.copy(alpha = .75f),
                fontSize = 18.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun QuietOrSceneLine(description: String) {
    val quiet by remember {
        AudioVisualState.visualFrames
            .map { it.level < .004f }
            .distinctUntilChanged()
    }.collectAsState(initial = AudioVisualState.visualFrames.value.level < .004f)
    Text(
        if (quiet) "等待可捕获的音乐或视频声音…" else description,
        color = muted,
        fontSize = 13.sp,
        letterSpacing = .5.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun BandRow() {
    val bands by remember {
        AudioVisualState.visualFrames.map { frame ->
            Triple(
                (frame.bass * 100f).toInt().coerceIn(0, 100),
                (frame.body * 100f).toInt().coerceIn(0, 100),
                (frame.air * 100f).toInt().coerceIn(0, 100),
            )
        }.distinctUntilChanged()
    }.collectAsState(
        initial = AudioVisualState.visualFrames.value.let { frame ->
            Triple(
                (frame.bass * 100f).toInt().coerceIn(0, 100),
                (frame.body * 100f).toInt().coerceIn(0, 100),
                (frame.air * 100f).toInt().coerceIn(0, 100),
            )
        },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        BandPill("低频", bands.first / 100f)
        BandPill("律动", bands.second / 100f)
        BandPill("星尘", bands.third / 100f)
    }
}

@Composable
private fun BandPill(name: String, value: Float) {
    Row(
        Modifier.width(76.dp).clip(RoundedCornerShape(20.dp)).background(Color(0x2AFFFFFF)).padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, color = muted, fontSize = 10.sp)
        Text(" ${((value * 100).toInt()).coerceIn(0, 100).toString().padStart(3, '0')}", color = ivory, fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun SoundCanvas(scene: SoundScene, modifier: Modifier = Modifier) {
    val frame by AudioVisualState.visualFrames.collectAsState()
    val transition = rememberInfiniteTransition(label = "ambient motion")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
        label = "wave phase",
    )
    Crossfade(targetState = scene, label = "world transition") { visibleScene ->
        when (visibleScene) {
            SoundScene.FOREST -> ForestCanvas(frame, phase, modifier)
            SoundScene.GRAVITY -> GravityCanvas(frame, phase, modifier)
            SoundScene.DEEP_SEA -> DeepSeaCanvas(frame, phase, modifier)
            SoundScene.NIGHT_TIDE -> SeaCanvas(frame, phase, modifier)
            SoundScene.METEOR -> MeteorCanvas(frame, phase, modifier)
            SoundScene.RAIN_POND -> RainPondCanvas(frame, phase, modifier)
            SoundScene.RUNNER -> RunnerCanvas(frame, phase, modifier)
            SoundScene.FIREWORKS -> FireworksCanvas(frame, phase, modifier)
        }
    }
}

/** Floats drawn once from a single Random sequence. */
private class FrozenNoise(seed: Int, samples: Int) {
    private val values = FloatArray(samples)
    init {
        val random = Random(seed)
        for (index in values.indices) values[index] = random.nextFloat()
    }
    operator fun get(index: Int): Float = values[index]
}

/** Independent per-item seeds, in the order Random would have produced them. */
private class FrozenSeeds(count: Int, private val draws: Int, seedFor: (Int) -> Int) {
    private val values = Array(count) { index ->
        val random = Random(seedFor(index))
        FloatArray(draws) { random.nextFloat() }
    }
    fun get(index: Int, draw: Int): Float = values[index][draw]
}

private class FrozenBursts(bursts: Int, particles: Int, draws: Int, seedFor: (Int, Int) -> Int) {
    private val values = Array(bursts) { burst ->
        Array(particles) { particle ->
            val random = Random(seedFor(burst, particle))
            FloatArray(draws) { random.nextFloat() }
        }
    }
    fun get(burst: Int, particle: Int, draw: Int): Float = values[burst][particle][draw]
}

@Composable
private fun SeaCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val stars = remember { FrozenNoise(19, 82 * 2) }
    val sparks = remember { FrozenSeeds(34, 2) { it * 71 + 13 } }
    val ridgePath = remember { Path() }
    val crestPath = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pulse = frame.beat
        drawRect(Brush.verticalGradient(listOf(Color(0xFF101426), Color(0xFF101827), midnight), startY = 0f, endY = h))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF486A83).copy(alpha = .26f + frame.air * .12f), Color.Transparent), center = Offset(w * .52f, h * .45f), radius = w * .72f), radius = w * .72f, center = Offset(w * .52f, h * .45f))
        // Distant stars are deterministic and move only subtly with the music.
        repeat(82) { index ->
            val x = stars[index * 2] * w
            val y = stars[index * 2 + 1] * h * .65f
            val twinkle = (.12f + .30f * (0.5f + 0.5f * sin(phase * (1 + index % 5) + index)) + frame.air * .30f + pulse * .42f * (index % 4 * .18f + .28f)).coerceIn(0f, .96f)
            val radius = (if (index % 9 == 0) 1.7f else .8f) + frame.air * .9f + pulse * (index % 3 * .45f)
            drawCircle(Color(0xFFCDE7E6).copy(alpha = twinkle), radius, Offset(x, y))
        }
        // A soft moon-like light follows the overall energy.
        val glowCenter = Offset(w * .52f, h * .55f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE0D9C2).copy(alpha = .12f + frame.level * .12f + frame.bass * .13f + frame.air * .12f + pulse * .18f), Color(0xFF9CD8D0).copy(alpha = .06f + frame.body * .10f), Color.Transparent), center = glowCenter, radius = w * (.38f + frame.bass * .08f + pulse * .07f)), radius = w * (.38f + frame.bass * .08f + pulse * .07f), center = glowCenter)
        drawCircle(Color(0xFFECE5D3).copy(alpha = .55f + frame.air * .25f + pulse * .2f), radius = 2.1f + pulse * 3.2f + frame.bass * 1.4f, center = Offset(w * .52f, h * .455f))

        // Air-band energy becomes fine aurora sparks; bass hits briefly stretch
        // their trails, giving high frequencies and transients a distinct voice.
        repeat(34) { index ->
            val baseX = sparks.get(index, 0) * w
            val baseY = h * (.28f + sparks.get(index, 1) * .34f)
            val travel = 8f + frame.air * 22f
            val safeBaseX = baseX.coerceIn(travel + 1f, w - travel - 1f)
            val x = safeBaseX + sin(phase * (1 + index % 3) + index) * travel
            val y = baseY + sin(phase * 2f + index * 1.7f) * (3f + frame.air * 14f)
            val shimmer = (.08f + frame.air * .60f + pulse * .36f * (index % 5 * .12f + .35f)).coerceIn(0f, .9f)
            val tail = 3f + frame.air * 18f + pulse * 25f
            drawLine(Color(0xFFB8F2E4).copy(alpha = shimmer * .7f), Offset(x, y), Offset(x - tail * .25f, y - tail), strokeWidth = .7f + frame.air * .7f + pulse)
            drawCircle(Color(0xFFE3FFF6).copy(alpha = shimmer), radius = .7f + frame.air * 1.4f + pulse * .8f, center = Offset(x, y))
        }

        val horizon = h * .62f
        fun ridge(layer: Int, amplitude: Float, base: Float, color: Color, alpha: Float, phaseOffset: Float) {
            ridgePath.rewind()
            val points = 80
            for (i in 0..points) {
                val x = w * i / points
                val t = i.toFloat() / points
                val swell = sin(t * 2.7f * PI.toFloat() + phase * (1 + layer) + phaseOffset)
                val ripple = sin(t * 7.4f * PI.toFloat() - phase * 2f + phaseOffset * 2f)
                val music = (frame.bass * 48f + frame.body * 36f + frame.air * 18f + pulse * 58f) * sin(t * 4f * PI.toFloat() + phase)
                val y = base + swell * amplitude * (1f + frame.bass * .45f) + ripple * amplitude * .24f + music
                if (i == 0) ridgePath.moveTo(x, y) else ridgePath.lineTo(x, y)
            }
            ridgePath.lineTo(w, h)
            ridgePath.lineTo(0f, h)
            ridgePath.close()
            drawPath(ridgePath, Brush.verticalGradient(listOf(color.copy(alpha = alpha), Color(0xFF111925).copy(alpha = .92f), midnight), startY = base - amplitude, endY = h))
            crestPath.rewind()
            for (i in 0..points) {
                val x = w * i / points
                val t = i.toFloat() / points
                val y = base + sin(t * 2.7f * PI.toFloat() + phase * (1 + layer) + phaseOffset) * amplitude * (1f + frame.bass * .65f) + sin(t * 7.4f * PI.toFloat() - phase * 2f + phaseOffset * 2f) * amplitude * (.24f + frame.air * .28f) + (frame.bass * 48f + frame.body * 36f + frame.air * 18f + pulse * 58f) * sin(t * 4f * PI.toFloat() + phase)
                if (i == 0) crestPath.moveTo(x, y) else crestPath.lineTo(x, y)
            }
            drawPath(crestPath, color.copy(alpha = alpha * .65f), style = Stroke(width = if (layer == 2) 1.8f else 1.1f, cap = StrokeCap.Round))
        }
        ridge(0, h * .045f, horizon - h * .10f, Color(0xFF30485A), .55f, 1.2f)
        ridge(1, h * .055f, horizon - h * .025f, Color(0xFF436F78), .47f, 3.1f)
        ridge(2, h * (.050f + frame.body * .035f + pulse * .045f + frame.air * .02f), horizon + h * .055f, Color(0xFF82BFB2), .66f, 5.4f)

        // Tiny glints form a low, calm tide line.
        repeat(24) { i ->
            val t = i / 23f
            val x = t * w
            val y = horizon + h * .15f + sin(t * 8f * PI.toFloat() + phase * 2f) * (5f + frame.bass * 19f + pulse * 15f)
            val spread = (1f - t) * .35f + .12f
            drawLine(Color(0xFFBCE9DC).copy(alpha = .08f + frame.air * .28f + pulse * .15f), Offset(x - w * .018f, y), Offset(x + w * spread, y), strokeWidth = .7f + frame.air * .5f)
        }
    }
}

@Composable
private fun ForestCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val sparks = remember { FrozenSeeds(44, 2) { it * 43 + 7 } }
    val trunkPath = remember { Path() }
    val branchPath = remember { Path() }
    val rootPath = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val beat = frame.beat
        drawRect(Brush.verticalGradient(listOf(Color(0xFF071410), Color(0xFF10251D), Color(0xFF09130F)), endY = h))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF4B8A68).copy(alpha = .12f + frame.body * .14f), Color.Transparent), center = Offset(w * .5f, h * .57f), radius = w * .8f), radius = w * .8f, center = Offset(w * .5f, h * .57f))
        val ground = h * .82f

        // Roots and trunks sway with the bass; each tree has a stable identity.
        repeat(8) { tree ->
            val x = w * (.055f + tree * .128f)
            val height = h * (.20f + (tree % 3) * .055f)
            val sway = sin(phase * (1 + tree % 3) + tree * 1.3f) * (3f + frame.bass * 13f + beat * 7f)
            val crownY = ground - height
            trunkPath.rewind()
            trunkPath.moveTo(x, ground + 8f)
            trunkPath.cubicTo(x - 5f, ground - height * .32f, x + sway * .35f, ground - height * .62f, x + sway, crownY)
            val trunkColor = Color(0xFF8A9D75).copy(alpha = .34f + frame.body * .26f)
            drawPath(trunkPath, trunkColor, style = Stroke(width = 2.2f + frame.bass * 2.4f, cap = StrokeCap.Round))

            repeat(5) { branch ->
                val progress = .28f + branch * .13f
                val startX = x + sway * progress
                val startY = ground - height * progress
                val span = 13f + frame.body * 20f + beat * 12f
                repeat(2) { sideIndex ->
                    val side = if (sideIndex == 0) -1f else 1f
                    val tipX = startX + side * span + sway * .12f
                    val tipY = startY - height * (.12f + frame.body * .04f)
                    branchPath.rewind()
                    branchPath.moveTo(startX, startY)
                    branchPath.cubicTo(startX + side * 5f, startY - 4f, tipX - side * 6f, tipY + 5f, tipX, tipY)
                    drawPath(branchPath, trunkColor.copy(alpha = .82f), style = Stroke(width = 1.0f + frame.body * 1.3f, cap = StrokeCap.Round))
                    val leafPulse = .5f + .5f * sin(phase * (1 + (tree + branch + sideIndex) % 3) + tree + branch)
                    val leafRadius = 2.5f + frame.body * 6f + beat * 5f + leafPulse * 2f
                    val leafColor = if ((tree + branch + sideIndex) % 2 == 0) Color(0xFF9AD79E) else Color(0xFF69BCA6)
                    drawCircle(leafColor.copy(alpha = .22f + frame.body * .45f + beat * .2f), leafRadius, Offset(tipX, tipY))
                    if (frame.air > .12f || beat > .16f) {
                        drawCircle(Color(0xFFC8F5C7).copy(alpha = .08f + frame.air * .26f + beat * .2f), leafRadius * 1.8f, Offset(tipX, tipY))
                    }
                }
            }
        }

        // The forest floor answers the bass with soft root-like lines.
        repeat(12) { root ->
            val x = w * (root + .5f) / 12f
            rootPath.rewind()
            rootPath.moveTo(x, ground - 2f)
            rootPath.cubicTo(x + sin(phase * 2f + root) * (8f + frame.bass * 18f), ground + 10f, x - 12f, h * .90f, x + sin(phase + root) * 24f, h)
            drawPath(rootPath, Color(0xFF6CA982).copy(alpha = .08f + frame.bass * .13f), style = Stroke(width = 1.2f + frame.bass))
        }

        repeat(44) { index ->
            val baseX = sparks.get(index, 0) * w
            val baseY = h * (.22f + sparks.get(index, 1) * .56f)
            val x = baseX + sin(phase * (1 + index % 3) + index) * (4f + frame.air * 22f)
            val y = baseY + cos(phase * 2f + index) * (3f + frame.body * 9f)
            val sparkle = (.08f + frame.air * .48f + beat * .36f) * (.4f + .6f * (.5f + .5f * sin(phase * (1 + index % 4) + index)))
            drawCircle(Color(0xFFD7F5AA).copy(alpha = sparkle.coerceIn(0f, .88f)), .7f + frame.air * 1.3f + beat, Offset(x, y))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB507120E)), startY = h * .62f, endY = h))
    }
}

@Composable
private fun GravityCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val starField = remember { FrozenSeeds(96, 2) { it * 97 + 2 } }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val beat = frame.beat
        drawRect(Brush.verticalGradient(listOf(Color(0xFF090817), Color(0xFF17142D), Color(0xFF080B18)), endY = h))
        val center = Offset(w * (.5f + sin(phase) * .025f), h * .48f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF8276CC).copy(alpha = .16f + frame.body * .18f + beat * .12f), Color(0xFF3D5178).copy(alpha = .08f), Color.Transparent), center = center, radius = w * .62f), radius = w * .62f, center = center)

        repeat(96) { star ->
            val x = starField.get(star, 0) * w
            val y = starField.get(star, 1) * h
            val shimmer = .15f + .42f * (.5f + .5f * sin(phase * (1 + star % 4) + star)) + frame.air * .25f
            drawCircle(Color(0xFFDCD9FF).copy(alpha = shimmer.coerceAtMost(.9f)), if (star % 11 == 0) 1.5f else .75f, Offset(x, y))
        }

        repeat(4) { orbit ->
            val rx = w * (.14f + orbit * .075f) * (1f + frame.bass * .09f + beat * .08f)
            val ry = rx * (.44f + orbit * .035f)
            drawOval(
                color = Color(0xFFB5A8F3).copy(alpha = .14f + frame.body * .13f + beat * .12f),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = .7f + frame.air * .8f + beat)
            )
            val angle = phase * (1 + orbit % 3) + orbit * 1.7f
            val planet = Offset(center.x + cos(angle) * rx, center.y + sin(angle) * ry)
            val radius = 3.5f + orbit * 1.3f + frame.body * 5f + beat * 3f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE4B8), Color(0xFFB78CEA), Color(0xFF514A86)), center = planet, radius = radius * 3f), radius * 3f, planet)
            drawCircle(Color(0xFFECE6FF), radius, planet)
            drawCircle(Color(0xFFFFD7A3).copy(alpha = .5f + frame.air * .4f), radius * .32f, Offset(planet.x - radius * .25f, planet.y - radius * .25f))
        }

        val coreRadius = w * (.055f + frame.bass * .025f + beat * .035f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFEBC4), Color(0xFFA87EEA).copy(alpha = .75f), Color.Transparent), center = center, radius = coreRadius * 3.6f), coreRadius * 3.6f, center)
        drawCircle(Color(0xFFFFE9C6).copy(alpha = .72f + beat * .25f), coreRadius, center)
        if (beat > .04f) {
            drawCircle(Color(0xFFCFB8FF).copy(alpha = beat * .22f), w * (.15f + beat * .15f), center, style = Stroke(width = 1f + beat * 3f))
        }
        drawCircle(Color(0xFFAFA5EF).copy(alpha = .04f + frame.bass * .07f), w * (.29f + frame.bass * .06f + beat * .07f), center, style = Stroke(width = 1f))
    }
}

@Composable
private fun MeteorCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val starField = remember { FrozenNoise(527, 112 * 2) }
    val tailPath = remember { Path() }
    val filamentPath = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val beat = frame.beat.coerceIn(0f, 1f)
        val bass = frame.bass.coerceIn(0f, 1f)
        val body = frame.body.coerceIn(0f, 1f)
        val air = frame.air.coerceIn(0f, 1f)
        val progress = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)

        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF080916), Color(0xFF11152B), Color(0xFF080B18)),
                endY = h
            )
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF7B3D68).copy(alpha = .12f + bass * .09f), Color(0xFF354B78).copy(alpha = .07f), Color.Transparent),
                center = Offset(w * .55f, h * .39f),
                radius = w * (.72f + body * .08f)
            ),
            radius = w * (.72f + body * .08f),
            center = Offset(w * .55f, h * .39f)
        )

        // The meteor stays in place; star streaks stream upward to imply a downward dive.
        repeat(112) { index ->
            val baseX = starField[index * 2] * w
            val baseY = starField[index * 2 + 1] * h
            val speed = 2 + index % 5
            val y = (baseY - progress * h * speed).mod(h)
            val x = baseX + sin(phase * .7f + index) * w * (.003f + body * .012f)
            val streak = h * (.003f + air * .006f + beat * .004f) * (1f + (index % 3) * .35f)
            val alpha = (.18f + .32f * (.5f + .5f * sin(phase * (1 + index % 4) + index)) + air * .30f)
                .coerceIn(.10f, .86f)
            if (index % 4 == 0) {
                drawCircle(Color(0xFFE6E5FF).copy(alpha = alpha), .9f + air * 1.1f, Offset(x, y))
            } else {
                drawLine(
                    Color(0xFFD9E7FF).copy(alpha = alpha),
                    Offset(x, y + streak),
                    Offset(x - w * (.001f + body * .002f), y),
                    strokeWidth = .7f + air * .7f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Fixed head and an upward plume that sways gently from side to side.
        val center = Offset(w * .55f, h * .40f)
        val trailLength = minOf(w * (.34f + bass * .13f + beat * .10f), h * .28f)
        val headRadius = minOf(w * (.023f + bass * .008f + beat * .012f), h * .020f)
        val tailWidth = headRadius * (.72f + body * .62f + beat * 1.1f)
        val sway = sin(phase * (1.05f + body * .25f)) * w * (.018f + body * .034f + beat * .018f)
        val tailEnd = Offset(center.x + sway, center.y - trailLength)
        val controlOne = Offset(center.x - sway * .12f, center.y - trailLength * .30f)
        val controlTwo = Offset(center.x + sway * .42f, center.y - trailLength * .72f)
        tailPath.rewind()
        tailPath.moveTo(center.x, center.y)
        tailPath.cubicTo(controlOne.x, controlOne.y, controlTwo.x, controlTwo.y, tailEnd.x, tailEnd.y)

        val fireBrush = Brush.linearGradient(
            colors = listOf(Color(0xFFFF3D25).copy(alpha = .04f), Color(0xFFFF6A2C).copy(alpha = .55f), Color(0xFFFFD38A).copy(alpha = .95f), Color.White),
            start = tailEnd,
            end = center
        )
        drawPath(tailPath, fireBrush, style = Stroke(width = tailWidth * (3.1f + air * .55f), cap = StrokeCap.Round))
        drawPath(
            tailPath,
            Brush.linearGradient(
                colors = listOf(Color(0xFFFF3926).copy(alpha = .20f), Color(0xFFFF7B35).copy(alpha = .90f), Color(0xFFFFE5A4)),
                start = tailEnd,
                end = center
            ),
            style = Stroke(width = tailWidth, cap = StrokeCap.Round)
        )

        // Fine flame filaments spread upward with treble and flare wider on beats.
        repeat(5) { filament ->
            val side = if (filament % 2 == 0) 1f else -1f
            val spread = (filament - 2) * headRadius * (.34f + air * .30f + beat * .58f)
            val end = Offset(tailEnd.x + spread, tailEnd.y - filament * 2f)
            val c1 = Offset(center.x + spread * .12f, center.y - trailLength * .34f)
            val c2 = Offset(end.x - spread * .45f + sway * side * .14f, end.y + trailLength * .28f)
            filamentPath.rewind()
            filamentPath.moveTo(center.x, center.y)
            filamentPath.cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
            drawPath(
                filamentPath,
                Color(if (filament % 2 == 0) 0xFFFFD37A else 0xFFFF5738).copy(alpha = .24f + air * .28f + beat * .25f),
                style = Stroke(width = 1.2f + air * 1.5f + beat * 2f, cap = StrokeCap.Round)
            )
        }

        // Embers travel upward through the plume instead of carrying the meteor across the screen.
        repeat(28) { spark ->
            val t = ((progress * (.7f + spark % 4 * .17f) + spark * .173f) % 1f).coerceIn(0f, 1f)
            val inverse = 1f - t
            val x = inverse * inverse * inverse * center.x +
                3f * inverse * inverse * t * controlOne.x +
                3f * inverse * t * t * controlTwo.x +
                t * t * t * tailEnd.x
            val y = inverse * inverse * inverse * center.y +
                3f * inverse * inverse * t * controlOne.y +
                3f * inverse * t * t * controlTwo.y +
                t * t * t * tailEnd.y
            val sparkSize = (.7f + air * 1.7f + beat * 1.2f) * (1f - t * .45f)
            val sparkColor = when (spark % 3) {
                0 -> Color(0xFFFFF0C2)
                1 -> Color(0xFFFFA044)
                else -> Color(0xFFFF5636)
            }
            drawCircle(sparkColor.copy(alpha = (.25f + air * .48f + beat * .22f).coerceAtMost(.95f)), sparkSize, Offset(x, y))
        }

        // The stationary head pulses in place while the tail and nearby sky answer to music.
        val coronaRadius = headRadius * (4.6f + beat * 1.5f)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = .72f + beat * .25f), Color(0xFFFFD578).copy(alpha = .72f), Color(0xFFFF6436).copy(alpha = .38f), Color.Transparent),
                center = center,
                radius = coronaRadius
            ),
            radius = coronaRadius,
            center = center
        )
        drawCircle(Color(0xFFFFF7D9), headRadius * (.78f + beat * .22f), center)
        drawCircle(Color.White.copy(alpha = .86f), headRadius * .34f, Offset(center.x - headRadius * .19f, center.y - headRadius * .16f))

        if (beat > .035f) {
            val shockRadius = headRadius * (2.6f + beat * 7f)
            drawCircle(
                Color(0xFFFFC98A).copy(alpha = beat * .30f),
                radius = shockRadius,
                center = center,
                style = Stroke(width = 1.5f + beat * 4f)
            )
        }
    }
}

@Composable
private fun RainPondCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val drops = remember { FrozenNoise(982, 260 * 2) }
    val waterPath = remember { Path() }
    val shorePath = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val level = frame.level.coerceIn(0f, 1f)
        val bass = frame.bass.coerceIn(0f, 1f)
        val body = frame.body.coerceIn(0f, 1f)
        val air = frame.air.coerceIn(0f, 1f)
        val beat = frame.beat.coerceIn(0f, 1f)
        val rainAmount = (.16f + level * 2.1f + body * .22f + air * .24f + beat * .12f).coerceIn(.16f, 1f)
        val progress = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)
        val waterline = h * .55f
        val surfaceAmplitude = h * (.006f + bass * .018f + body * .009f)

        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF0A101D), Color(0xFF101D2B), Color(0xFF0A1520)),
                endY = waterline
            )
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF567B83).copy(alpha = .10f + air * .09f), Color.Transparent),
                center = Offset(w * .46f, h * .34f),
                radius = w * .82f
            ),
            radius = w * .82f,
            center = Offset(w * .46f, h * .34f)
        )

        // Low clouds gather above the pond; the glow shifts with the music's energy.
        repeat(5) { cloud ->
            val x = w * (.08f + cloud * .22f) + sin(phase * .35f + cloud) * w * (.012f + body * .025f)
            val y = h * (.13f + (cloud % 2) * .10f)
            val radius = w * (.16f + (cloud % 3) * .035f)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFF71808C).copy(alpha = .055f + level * .10f), Color.Transparent),
                    center = Offset(x, y),
                    radius = radius
                ),
                radius = radius,
                center = Offset(x, y)
            )
        }

        // The pond surface rolls gently; low frequencies deepen the waves.
        waterPath.rewind()
        waterPath.moveTo(0f, waterline)
        for (step in 1..64) {
            val x = w * step / 64f
            val y = waterline +
                sin(x / w * 2f * PI.toFloat() + phase * .65f) * surfaceAmplitude +
                sin(x / w * 5f * PI.toFloat() - phase * .42f) * surfaceAmplitude * .34f
            waterPath.lineTo(x, y)
        }
        waterPath.lineTo(w, h)
        waterPath.lineTo(0f, h)
        waterPath.close()
        drawPath(
            waterPath,
            Brush.verticalGradient(
                listOf(Color(0xFF27434A).copy(alpha = .90f), Color(0xFF122A34), Color(0xFF091922)),
                startY = waterline,
                endY = h
            )
        )
        shorePath.rewind()
        shorePath.moveTo(0f, waterline)
        for (step in 1..64) {
            val x = w * step / 64f
            val y = waterline +
                sin(x / w * 2f * PI.toFloat() + phase * .65f) * surfaceAmplitude +
                sin(x / w * 5f * PI.toFloat() - phase * .42f) * surfaceAmplitude * .34f
            shorePath.lineTo(x, y)
        }
        drawPath(
            shorePath,
            Color(0xFF9AC9C4).copy(alpha = .20f + air * .18f + beat * .12f),
            style = Stroke(width = 1.2f + air * 1.2f + beat * 1.4f, cap = StrokeCap.Round)
        )

        // Each rain thread loops smoothly and changes density, weight and slant with the sound.
        val dropCount = (74 + rainAmount * 156f + air * 28f).toInt().coerceAtMost(260)
        repeat(dropCount) { index ->
            val baseX = drops[index * 2] * w
            val cycle = (progress * (2 + index % 4) + index * .618034f) % 1f
            val drift = sin(phase * (1 + index % 3) + index * .7f) * w * (.004f + body * .025f)
            val x = (baseX + drift).mod(w)
            val localWaterline = waterline +
                sin(x / w * 2f * PI.toFloat() + phase * .65f) * surfaceAmplitude
            if (cycle < .76f) {
                val fall = cycle / .76f
                val y = fall * localWaterline
                val streak = 5f + rainAmount * 10f + bass * 8f + beat * 7f
                val slant = w * (.006f + body * .022f + sin(phase + index) * .003f)
                val width = .65f + rainAmount * .75f + bass * .8f
                val alpha = (.16f + rainAmount * .30f + air * .24f).coerceIn(.12f, .82f)
                drawLine(
                    Color(0xFFB8D8DC).copy(alpha = alpha),
                    Offset(x, y),
                    Offset(x + slant, y + streak),
                    strokeWidth = width,
                    cap = StrokeCap.Round
                )
            } else if (index < 18) {
                // A falling drop lands, then its ring expands and fades before the next impact.
                val rippleAge = (cycle - .76f) / .24f
                val splashX = x
                val splashY = localWaterline + h * .018f
                val rippleX = 3f + rippleAge * (16f + bass * 22f + beat * 18f)
                val rippleY = rippleX * (.22f + body * .08f)
                val alpha = ((1f - rippleAge) * (.20f + air * .14f + beat * .22f)).coerceIn(0f, .45f)
                drawOval(
                    color = Color(0xFFB6E7E2).copy(alpha = alpha),
                    topLeft = Offset(splashX - rippleX, splashY - rippleY),
                    size = Size(rippleX * 2f, rippleY * 2f),
                    style = Stroke(width = 1f + air * .8f + beat * 1.2f)
                )
                if (rippleAge < .12f) {
                    val splashAlpha = (1f - rippleAge / .12f) * (.18f + beat * .30f)
                    drawLine(
                        Color(0xFFD8FFF2).copy(alpha = splashAlpha),
                        Offset(splashX, splashY),
                        Offset(splashX - 2f, splashY - 4f - bass * 5f),
                        strokeWidth = 1f + beat * 1.4f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        Color(0xFFD8FFF2).copy(alpha = splashAlpha),
                        Offset(splashX, splashY),
                        Offset(splashX + 3f, splashY - 3f - bass * 4f),
                        strokeWidth = 1f + beat * 1.4f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // A beat sends an additional broad wave across the pond.
        if (beat > .035f) {
            val ringX = w * .52f
            val ringY = waterline + h * .10f
            val ringRadius = w * (.06f + beat * .20f + bass * .035f)
            drawOval(
                color = Color(0xFFA6DED4).copy(alpha = beat * .22f),
                topLeft = Offset(ringX - ringRadius, ringY - ringRadius * .22f),
                size = Size(ringRadius * 2f, ringRadius * .44f),
                style = Stroke(width = 1f + beat * 4f)
            )
        }

        // Faint reflections stretch across the dark water and break apart on each beat.
        repeat(8) { line ->
            val y = waterline + h * (.10f + line * .047f)
            val x = w * (.12f + (line * 37 % 70) / 100f)
            val length = w * (.035f + air * .09f + beat * .06f)
            val shimmer = (.05f + air * .10f + beat * .08f) * (.55f + .45f * sin(phase * (1 + line % 3) + line))
            drawLine(
                Color(0xFFBDDCD5).copy(alpha = shimmer.coerceIn(0f, .34f)),
                Offset(x - length, y + sin(phase + line) * h * .006f),
                Offset(x + length, y - sin(phase + line) * h * .006f),
                strokeWidth = .8f + air * .8f + beat
            )
        }
    }
}

@Composable
private fun FireworksCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val sky = remember { FrozenNoise(20261206, 92 * 2) }
    val embers = remember { FrozenBursts(4, 80, 3) { burst, particle -> burst * 4099 + particle * 173 } }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bass = frame.bass.coerceIn(0f, 1f)
        val body = frame.body.coerceIn(0f, 1f)
        val air = frame.air.coerceIn(0f, 1f)
        val beat = frame.beat.coerceIn(0f, 1f)
        val progress = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)

        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF090D1D), Color(0xFF171A38), Color(0xFF282342), Color(0xFF101827)),
                endY = h
            )
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF684D92).copy(alpha = .16f + air * .12f), Color.Transparent),
                center = Offset(w * .5f, h * .36f),
                radius = w * .85f
            ),
            radius = w * .85f,
            center = Offset(w * .5f, h * .36f)
        )

        // A steady night sky gives the bursts a clear backdrop.
        repeat(92) { index ->
            val x = sky[index * 2] * w
            val y = sky[index * 2 + 1] * h * .69f
            val alpha = (.16f + .34f * (.5f + .5f * sin(phase * (1 + index % 4) + index)) + air * .30f)
                .coerceIn(.08f, .88f)
            val radius = if (index % 12 == 0) 1.7f + air else .65f + air * .5f
            drawCircle(Color(0xFFE6E5FF).copy(alpha = alpha), radius, Offset(x, y))
        }

        // A quiet, blocky skyline anchors the horizon without competing with the fireworks.
        val skylineY = h * .79f
        drawRect(Color(0xFF101827), Offset(0f, skylineY), Size(w, h - skylineY))
        val buildings = listOf(.11f, .17f, .09f, .22f, .13f, .19f, .10f, .16f, .24f, .12f)
        var buildingX = -w * .02f
        buildings.forEachIndexed { index, fraction ->
            val buildingWidth = w * (.075f + index % 3 * .012f)
            val buildingHeight = h * fraction
            drawRect(
                Color(if (index % 2 == 0) 0xFF172035 else 0xFF1B203B),
                Offset(buildingX, skylineY - buildingHeight),
                Size(buildingWidth, buildingHeight)
            )
            if (index % 2 == 1) {
                repeat(3) { window ->
                    drawRect(
                        Color(0xFFFFD993).copy(alpha = .20f + air * .22f),
                        Offset(buildingX + buildingWidth * (.25f + (window % 2) * .32f), skylineY - buildingHeight + h * (.025f + window * .018f)),
                        Size(w * .006f, h * .012f)
                    )
                }
            }
            buildingX += buildingWidth * .88f
        }

        val colors = listOf(
            Color(0xFFFFD36E), Color(0xFFFF6C8C), Color(0xFF73E5D1),
            Color(0xFF9C8BFF), Color(0xFFFF9F62), Color(0xFFB8EB76)
        )
        val launchSites = listOf(.18f, .42f, .70f, .86f)
        val burstHeights = listOf(.24f, .34f, .20f, .29f)
        val launchDuration = .24f

        // Staggered rockets rise, burst into radial petals, then fall away as glowing embers.
        repeat(4) { burst ->
            val cycle = (progress * 2f + burst * .25f) % 1f
            val launchPoint = Offset(w * launchSites[burst], skylineY)
            val center = Offset(
                w * (launchSites[burst] + sin(phase * .25f + burst) * (.012f + body * .018f)),
                h * burstHeights[burst]
            )
            val color = colors[(burst + (air * 3f).toInt()) % colors.size]
            val maxRadius = w * (.13f + bass * .07f + body * .025f + beat * .07f)
            val particleCount = 42 + (air * 18f).toInt() + (beat * 10f).toInt()

            if (cycle < launchDuration) {
                val rise = (cycle / launchDuration).coerceIn(0f, 1f)
                val easedRise = rise * rise * (3f - 2f * rise)
                val rocket = Offset(
                    launchPoint.x + (center.x - launchPoint.x) * easedRise,
                    launchPoint.y + (center.y - launchPoint.y) * easedRise
                )
                drawLine(
                    Brush.linearGradient(
                        listOf(Color.Transparent, color.copy(alpha = .68f + air * .2f), Color.White.copy(alpha = .88f)),
                        start = launchPoint,
                        end = rocket
                    ),
                    launchPoint,
                    rocket,
                    strokeWidth = 1.5f + air * 2f + beat * 2f,
                    cap = StrokeCap.Round
                )
                drawCircle(
                    Brush.radialGradient(listOf(Color.White, color, Color.Transparent), center = rocket, radius = w * .018f),
                    radius = w * .018f,
                    center = rocket
                )
            } else {
                val age = ((cycle - launchDuration) / (1f - launchDuration)).coerceIn(0f, 1f)
                val expansion = 1f - (1f - age) * (1f - age)
                val fade = (1f - age).coerceIn(0f, 1f)
                val gravity = h * (.045f + bass * .035f) * age * age

                // A short-lived central flash marks the instant of impact.
                val flash = (1f - age / .16f).coerceIn(0f, 1f)
                if (flash > 0f) {
                    val flashRadius = w * (.018f + flash * (.028f + beat * .02f))
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = flash), color.copy(alpha = flash * .75f), Color.Transparent),
                            center = center,
                            radius = flashRadius
                        ),
                        radius = flashRadius,
                        center = center
                    )
                }

                val drawnParticles = particleCount.coerceAtMost(80)
                repeat(drawnParticles) { particle ->
                    val baseAngle = 2f * PI.toFloat() * particle / particleCount
                    val angle = baseAngle + (embers.get(burst, particle, 0) - .5f) * .10f + phase * .018f
                    val speed = .68f + embers.get(burst, particle, 1) * .48f
                    val radius = maxRadius * expansion * speed
                    val gravityDrop = gravity * (.72f + embers.get(burst, particle, 2) * .65f)
                    val x = center.x + kotlin.math.cos(angle) * radius
                    val y = center.y + kotlin.math.sin(angle) * radius + gravityDrop
                    val tailRadius = (radius - maxRadius * (.065f + body * .025f)).coerceAtLeast(0f)
                    val tailX = center.x + kotlin.math.cos(angle) * tailRadius
                    val tailY = center.y + kotlin.math.sin(angle) * tailRadius + gravityDrop * .78f
                    val particleColor = when (particle % 5) {
                        0 -> Color.White
                        1, 2 -> color
                        3 -> colors[(burst + 2) % colors.size]
                        else -> Color(0xFFFFB76A)
                    }
                    val alpha = (fade * (.72f + air * .24f + beat * .12f)).coerceIn(0f, 1f)
                    drawLine(
                        particleColor.copy(alpha = alpha),
                        Offset(tailX, tailY),
                        Offset(x, y),
                        strokeWidth = .9f + air * 1.15f + beat * 1.1f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        particleColor.copy(alpha = alpha),
                        radius = .7f + air * 1.1f + beat * .8f,
                        center = Offset(x, y)
                    )
                }

                // The expanding ring gets a little broader on a strong beat.
                if (age < .42f) {
                    val ringRadius = maxRadius * (age / .42f) * (.62f + beat * .38f)
                    drawCircle(
                        color.copy(alpha = (1f - age / .42f) * (.18f + beat * .24f)),
                        radius = ringRadius,
                        center = center,
                        style = Stroke(width = 1.2f + beat * 2.2f)
                    )
                }
            }
        }

        // Short ground-level glimmers answer the bass without obscuring the skyline.
        repeat(24) { glimmer ->
            val x = (glimmer * w / 24f + sin(phase + glimmer) * w * .008f).mod(w)
            val y = skylineY - h * (.008f + (glimmer % 4) * .003f)
            val alpha = (.06f + bass * .12f + beat * .18f) * (.5f + .5f * sin(phase * 2f + glimmer))
            drawCircle(Color(0xFFFFC66E).copy(alpha = alpha.coerceIn(0f, .38f)), .8f + air, Offset(x, y))
        }
    }
}

@Composable
private fun RunnerCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val farStars = remember { FrozenNoise(441, 76 * 2) }
    val farHillPath = remember { Path() }
    val nearHillPath = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bass = frame.bass.coerceIn(0f, 1f)
        val body = frame.body.coerceIn(0f, 1f)
        val air = frame.air.coerceIn(0f, 1f)
        val beat = frame.beat.coerceIn(0f, 1f)
        val progress = (phase / (2f * PI.toFloat())).coerceIn(0f, 1f)
        val groundY = h * .72f
        val unit = (h * .010f).coerceIn(11f, 24f)
        // Camera follows the runner: he faces and runs toward the right while the course streams left.
        val runnerX = w * .34f
        val runRate = 2.7f + body * 1.7f + bass * .55f + beat * .8f
        val runPhase = phase * runRate
        val stride = sin(runPhase)
        // Keep lift as a normalized amount; multiplying it by unit again made the knees fly upward.
        val strideLiftA = maxOf(0f, stride)
        val strideLiftB = maxOf(0f, -stride)
        val bodyBob = kotlin.math.abs(sin(runPhase * 2f)) * unit * (.10f + body * .18f)
        val jumpWave = maxOf(0f, sin(phase * (2.2f + body * 1.5f) + .55f))
        val jumpGate = jumpWave * jumpWave * jumpWave * jumpWave
        val jumpHeight = h * (.008f + beat * .09f) * jumpGate
        val footY = groundY - jumpHeight - bodyBob
        val animationEnergy = (.25f + body * .48f + beat * .42f).coerceIn(.15f, 1f)

        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF101127), Color(0xFF1A2344), Color(0xFF31515C), Color(0xFF182D36)),
                endY = h
            )
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF8266C5).copy(alpha = .12f + air * .12f), Color.Transparent),
                center = Offset(w * .73f, h * .29f),
                radius = w * .75f
            ),
            radius = w * .75f,
            center = Offset(w * .73f, h * .29f)
        )

        // The scenery moves in one direction at three distinct parallax speeds.
        val farShift = (progress * w + sin(phase) * w * .004f).mod(w)
        val nearShift = (progress * w * 2f + sin(phase * 2f) * w * .006f).mod(w)
        repeat(76) { index ->
            val baseX = farStars[index * 2] * w
            val y = farStars[index * 2 + 1] * h * .48f
            val x = (baseX - farShift * .28f).mod(w)
            val blink = (.18f + .42f * (.5f + .5f * sin(phase * (1 + index % 4) + index)) + air * .28f)
                .coerceIn(.08f, .92f)
            val radius = if (index % 10 == 0) 1.7f + air else .7f + air * .6f
            drawCircle(Color(0xFFD9E8D9).copy(alpha = blink), radius, Offset(x, y))
        }

        // Distant mountain ridges drift slowly, with the closer ridge moving a little faster.
        for (tile in -1..2) {
            val x0 = tile * w - farShift
            farHillPath.rewind()
            farHillPath.moveTo(x0, h * .59f)
            farHillPath.lineTo(x0 + w * .12f, h * .46f)
            farHillPath.lineTo(x0 + w * .22f, h * .54f)
            farHillPath.lineTo(x0 + w * .39f, h * .39f)
            farHillPath.lineTo(x0 + w * .56f, h * .55f)
            farHillPath.lineTo(x0 + w * .73f, h * .43f)
            farHillPath.lineTo(x0 + w, h * .57f)
            farHillPath.lineTo(x0 + w, groundY)
            farHillPath.lineTo(x0, groundY)
            farHillPath.close()
            drawPath(farHillPath, Color(0xFF243451).copy(alpha = .92f))
        }
        for (tile in -1..2) {
            val x0 = tile * w - nearShift
            nearHillPath.rewind()
            nearHillPath.moveTo(x0, h * .65f)
            nearHillPath.lineTo(x0 + w * .18f, h * .56f)
            nearHillPath.lineTo(x0 + w * .33f, h * .63f)
            nearHillPath.lineTo(x0 + w * .53f, h * .52f)
            nearHillPath.lineTo(x0 + w * .70f, h * .62f)
            nearHillPath.lineTo(x0 + w * .88f, h * .53f)
            nearHillPath.lineTo(x0 + w, h * .59f)
            nearHillPath.lineTo(x0 + w, groundY + h * .02f)
            nearHillPath.lineTo(x0, groundY + h * .02f)
            nearHillPath.close()
            drawPath(nearHillPath, Color(0xFF31515A).copy(alpha = .92f))
        }

        // Landmarks share the mountain's slow leftward parallax.
        val moonX = (w * .77f - farShift * .22f).mod(w)
        val moonCenter = Offset(moonX, h * .20f)
        drawCircle(Color(0xFFE8D7A8).copy(alpha = .70f + air * .18f), w * .035f, moonCenter)
        drawCircle(Color(0xFFB5C6C0).copy(alpha = .13f), w * (.055f + beat * .015f), moonCenter)
        val ruinX = (w * .58f - nearShift * 1.25f).mod(w)
        drawRect(Color(0xFF172338), Offset(ruinX, h * .53f), Size(w * .12f, h * .09f))
        drawRect(Color(0xFF172338), Offset(ruinX + w * .025f, h * .49f), Size(w * .025f, h * .04f))
        drawRect(Color(0xFF172338), Offset(ruinX + w * .075f, h * .50f), Size(w * .02f, h * .03f))
        drawRect(Color(0xFF9BC9B0).copy(alpha = .42f + air * .25f), Offset(ruinX + w * .035f, h * .56f), Size(w * .012f, h * .024f))

        // The foreground has a strong, steady leftward flow; music modulates its speed subtly.
        val tileWidth = w * .23f
        val worldWidth = tileWidth * 14f
        val speedPulse = sin(phase * 2f) * tileWidth * (.025f + body * .055f + beat * .025f)
        val frontShift = (progress * worldWidth * 3f + speedPulse).mod(worldWidth)
        drawRect(Color(0xFF101B29), Offset(0f, groundY), Size(w, h - groundY))
        drawRect(Color(0xFF253B43), Offset(0f, groundY), Size(w, h * .018f))
        drawLine(Color(0xFF8CC9B2).copy(alpha = .32f + beat * .25f), Offset(0f, groundY), Offset(w, groundY), strokeWidth = 1.4f + beat * 1.5f)

        // Repeated road marks move left with the foreground instead of wobbling in place.
        val roadPeriod = w * .58f
        val roadShift = (progress * roadPeriod * 3f + speedPulse * 2f).mod(roadPeriod)
        val dashSpacing = roadPeriod / 5f
        repeat(15) { mark ->
            val x = (mark * dashSpacing - roadShift).mod(roadPeriod)
            drawRect(
                Color(0xFF8EA99A).copy(alpha = .28f + bass * .20f),
                Offset(x, groundY + h * .12f),
                Size(w * .065f, h * .006f)
            )
        }

        // Plants, stones and lanterns are anchored to the scrolling world; their roots move left.
        repeat(14) { item ->
            val x = (item * tileWidth - frontShift).mod(worldWidth)
            if (x < w + tileWidth) {
                val base = groundY + h * .012f
                when (item % 4) {
                    0 -> {
                        val sway = sin(runPhase * .22f + item) * unit * (.05f + body * .10f)
                        drawLine(Color(0xFF88C887), Offset(x, base), Offset(x + sway, base - unit * 1.2f), strokeWidth = unit * .13f, cap = StrokeCap.Round)
                        drawCircle(Color(0xFFB4E99C), unit * .23f, Offset(x + sway, base - unit * 1.2f))
                    }
                    1 -> {
                        drawRect(Color(0xFF735D57), Offset(x, base - unit * .52f), Size(unit * 1.1f, unit * .52f))
                        drawRect(Color(0xFF9E8877), Offset(x + unit * .15f, base - unit * .50f), Size(unit * .55f, unit * .22f))
                    }
                    2 -> {
                        drawRect(Color(0xFF6D9A72), Offset(x, base - unit * 1.15f), Size(unit * .62f, unit * 1.15f))
                        drawRect(Color(0xFF9FD890), Offset(x - unit * .40f, base - unit * .72f), Size(unit * .40f, unit * .40f))
                        drawRect(Color(0xFF9FD890), Offset(x + unit * .62f, base - unit * .92f), Size(unit * .42f, unit * .40f))
                        drawRect(Color(0xFFDAA477), Offset(x + unit * .18f, base - unit * .32f), Size(unit * .18f, unit * .18f))
                    }
                    else -> {
                        val postHeight = unit * (1.35f + beat * .35f)
                        drawRect(Color(0xFF526D70), Offset(x, base - postHeight), Size(unit * .30f, postHeight))
                        drawRect(Color(0xFFFFD58A).copy(alpha = .62f + air * .28f), Offset(x - unit * .18f, base - postHeight - unit * .35f), Size(unit * .66f, unit * .43f))
                        drawCircle(Color(0xFFFFD58A).copy(alpha = .16f + air * .15f), unit * .85f, Offset(x + unit * .15f, base - postHeight - unit * .14f))
                    }
                }
            }
        }

        // A small trail of dust slides left from the runner's planted foot.
        repeat(12) { particle ->
            val travel = (progress * w * 3.4f + particle * w * .10f).mod(w * 1.2f)
            val x = (runnerX - travel).mod(w)
            val y = groundY - unit * (.16f + particle % 4 * .14f) + sin(phase * 2f + particle) * unit * .08f
            val alpha = (.10f + body * .16f + beat * .18f).coerceIn(.08f, .42f)
            drawCircle(Color(0xFFB8D8C2).copy(alpha = alpha), unit * (.06f + air * .035f), Offset(x, y))
        }

        // The runner stays in the camera's forward lane; his head, torso and eyes face right.
        val shadowAlpha = (.34f - jumpHeight / h * .85f).coerceIn(.08f, .34f)
        drawOval(
            color = Color(0xFF8FE8CB).copy(alpha = shadowAlpha),
            topLeft = Offset(runnerX - unit * 1.5f, groundY - unit * .16f),
            size = Size(unit * 3f, unit * .42f)
        )
        if (beat > .045f) {
            val ringRadius = unit * (1.8f + beat * 5f)
            drawOval(
                color = Color(0xFF8FE8CB).copy(alpha = beat * .24f),
                topLeft = Offset(runnerX - ringRadius, groundY - ringRadius * .18f),
                size = Size(ringRadius * 2f, ringRadius * .36f),
                style = Stroke(width = 1f + beat * 3f)
            )
        }

        val cell = unit * .48f
        val forwardLean = unit * (.20f + animationEnergy * .13f)
        val hip = Offset(runnerX + forwardLean, footY - unit * 2.0f)
        val kneeA = Offset(runnerX + forwardLean + stride * unit * .82f, footY - unit * (.92f + strideLiftA * .16f))
        val footA = Offset(runnerX + forwardLean + stride * unit * 1.30f, footY - unit * strideLiftA * .72f)
        val kneeB = Offset(runnerX + forwardLean - stride * unit * .82f, footY - unit * (.92f + strideLiftB * .16f))
        val footB = Offset(runnerX + forwardLean - stride * unit * 1.30f, footY - unit * strideLiftB * .72f)
        val pants = Color(0xFF526A9B)
        val shoe = Color(0xFFE9F0D4)
        drawLine(pants, hip, kneeA, strokeWidth = cell * 1.18f, cap = StrokeCap.Square)
        drawLine(pants, kneeA, footA, strokeWidth = cell * 1.08f, cap = StrokeCap.Square)
        drawLine(pants, hip, kneeB, strokeWidth = cell * 1.18f, cap = StrokeCap.Square)
        drawLine(pants, kneeB, footB, strokeWidth = cell * 1.08f, cap = StrokeCap.Square)
        drawLine(shoe, footA, Offset(footA.x + cell * .72f, footA.y), strokeWidth = cell * .72f, cap = StrokeCap.Square)
        drawLine(shoe, footB, Offset(footB.x + cell * .72f, footB.y), strokeWidth = cell * .72f, cap = StrokeCap.Square)

        val shoulder = Offset(runnerX + forwardLean, footY - unit * 4.22f)
        val armSwing = -stride
        val elbowA = Offset(runnerX + forwardLean + armSwing * unit * .72f, footY - unit * 3.55f)
        val handA = Offset(runnerX + forwardLean + armSwing * unit * 1.22f, footY - unit * (3.02f + animationEnergy * .14f))
        val elbowB = Offset(runnerX + forwardLean - armSwing * unit * .72f, footY - unit * 3.58f)
        val handB = Offset(runnerX + forwardLean - armSwing * unit * 1.22f, footY - unit * 3.00f)
        val jacket = Color(0xFF65C9AE)
        val skin = Color(0xFFFFD2A0)
        val trim = Color(0xFFFFC66E)
        drawLine(jacket, shoulder, elbowA, strokeWidth = cell * 1.22f, cap = StrokeCap.Square)
        drawLine(skin, elbowA, handA, strokeWidth = cell * .78f, cap = StrokeCap.Square)
        drawLine(jacket, shoulder, elbowB, strokeWidth = cell * 1.22f, cap = StrokeCap.Square)
        drawLine(skin, elbowB, handB, strokeWidth = cell * .78f, cap = StrokeCap.Square)

        val torsoTop = footY - unit * 4.55f
        drawRect(jacket, Offset(runnerX - unit * .62f + forwardLean, torsoTop), Size(unit * 1.42f, unit * 2.22f))
        drawRect(trim, Offset(runnerX - unit * .62f + forwardLean, footY - unit * 3.80f), Size(unit * 1.42f, unit * .26f))
        val headTop = footY - unit * 6.15f
        drawRect(skin, Offset(runnerX - unit * .40f + forwardLean, headTop + unit * .28f), Size(unit * 1.18f, unit * 1.44f))
        drawRect(Color(0xFF342B3A), Offset(runnerX - unit * .50f + forwardLean, headTop), Size(unit * 1.35f, unit * .50f))
        drawRect(Color(0xFF342B3A), Offset(runnerX - unit * .64f + forwardLean, headTop + unit * .30f), Size(unit * .32f, unit * .83f))
        drawRect(Color(0xFF26313A), Offset(runnerX + unit * .48f + forwardLean, headTop + unit * .78f), Size(unit * .12f, unit * .12f))

        // A short scarf streams behind him; air-band energy makes it flutter.
        val scarfEnd = Offset(
            runnerX - unit * (1.10f + body * 1.0f + beat * .60f) + forwardLean,
            footY - unit * (4.05f + sin(runPhase * .7f) * (.22f + air * .28f))
        )
        drawLine(trim, Offset(runnerX - unit * .50f + forwardLean, footY - unit * 4.05f), scarfEnd, strokeWidth = cell * (.65f + air * .2f), cap = StrokeCap.Square)
        if (air > .08f || beat > .08f) {
            repeat(12) { spark ->
                val x = (runnerX - unit * (1.6f + (spark % 4) * .5f) - progress * w * 3f).mod(w)
                val y = footY - unit * (.3f + (spark % 5) * .55f) + sin(phase * (1 + spark % 3) + spark) * unit * .3f
                val alpha = (.18f + air * .34f + beat * .30f).coerceIn(.12f, .8f)
                drawCircle(Color(0xFFFFD58A).copy(alpha = alpha), unit * (.055f + air * .035f), Offset(x, y))
            }
        }
    }
}

@Composable
private fun DeepSeaCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    val planktonField = remember { FrozenSeeds(66, 2) { it * 53 + 9 } }
    val bellPath = remember { Path() }
    val tentaclePath = remember { Path() }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val beat = frame.beat
        drawRect(Brush.verticalGradient(listOf(Color(0xFF071927), Color(0xFF082D43), Color(0xFF06121F)), endY = h))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF2B9FA8).copy(alpha = .1f + frame.air * .12f), Color.Transparent), center = Offset(w * .5f, h * .34f), radius = w * .75f), radius = w * .75f, center = Offset(w * .5f, h * .34f))

        // Narrow shafts of light sway through the water column.
        repeat(9) { ray ->
            val topX = w * (ray + .5f) / 9f
            val bottomX = topX + sin(phase * (1 + ray % 3) + ray) * (8f + frame.body * 25f + beat * 12f)
            drawLine(
                brush = Brush.linearGradient(listOf(Color(0xFF8AE4D5).copy(alpha = .02f + frame.air * .055f), Color.Transparent)),
                start = Offset(topX, 0f), end = Offset(bottomX, h * (.48f + (ray % 3) * .08f)),
                strokeWidth = 9f + frame.body * 18f
            )
        }

        // Jellyfish bells expand on bass notes and their tendrils follow the mids.
        repeat(5) { creature ->
            val xBase = w * (.13f + creature * .185f)
            val x = xBase + sin(phase * (1 + creature % 3) + creature) * (7f + frame.body * 18f)
            val yBase = h * (.46f + (creature % 3) * .09f)
            val y = yBase + sin(phase * 2f + creature * 1.6f) * (5f + frame.bass * 15f)
            val radius = 15f + creature % 2 * 5f + frame.body * 9f + beat * 7f
            bellPath.rewind()
            bellPath.moveTo(x - radius, y)
            bellPath.cubicTo(x - radius * 1.05f, y - radius * 1.35f, x + radius * 1.05f, y - radius * 1.35f, x + radius, y)
            bellPath.cubicTo(x + radius * .75f, y + radius * .32f, x - radius * .75f, y + radius * .32f, x - radius, y)
            bellPath.close()
            val glow = Color(0xFF8CE7D7).copy(alpha = .18f + frame.air * .3f + beat * .18f)
            drawPath(bellPath, Brush.radialGradient(listOf(Color(0xFFD1FFF0).copy(alpha = .56f), glow, Color(0xFF4DB9C1).copy(alpha = .12f)), center = Offset(x, y - radius * .25f), radius = radius * 1.8f))
            drawPath(bellPath, Color(0xFFB4F4E6).copy(alpha = .5f), style = Stroke(width = 1f))
            repeat(4) { strand ->
                val startX = x - radius * .6f + strand * radius * .4f
                val length = 18f + frame.body * 26f + beat * 18f
                val sway = sin(phase * (1 + (creature + strand) % 3) + creature + strand) * (4f + frame.body * 9f)
                tentaclePath.rewind()
                tentaclePath.moveTo(startX, y + radius * .12f)
                tentaclePath.cubicTo(startX + sway, y + length * .35f, startX - sway, y + length * .7f, startX + sway * .45f, y + length)
                drawPath(tentaclePath, Color(0xFF83D9D1).copy(alpha = .24f + frame.air * .26f), style = Stroke(width = 1f + frame.air))
            }
        }

        // The low-frequency sonar ring blooms out across the ocean floor.
        if (beat > .02f) {
            val sonarCenter = Offset(w * .5f, h * .78f)
            drawCircle(Color(0xFF76D8E2).copy(alpha = beat * .2f), w * (.12f + beat * .2f), sonarCenter, style = Stroke(width = 1f + beat * 3f))
        }
        repeat(66) { plankton ->
            val baseX = planktonField.get(plankton, 0) * w
            val baseY = h * (.2f + planktonField.get(plankton, 1) * .72f)
            val x = baseX + sin(phase * (1 + plankton % 4) + plankton) * (3f + frame.air * 17f)
            val y = baseY + cos(phase * 2f + plankton * 1.3f) * (2f + frame.body * 8f)
            val alpha = (.08f + frame.air * .55f + beat * .26f) * (.35f + .65f * (.5f + .5f * sin(phase * (1 + plankton % 3) + plankton)))
            drawCircle(Color(0xFFA7FFE7).copy(alpha = alpha.coerceIn(0f, .9f)), .6f + frame.air * 1.5f + beat, Offset(x, y))
        }
    }
}

