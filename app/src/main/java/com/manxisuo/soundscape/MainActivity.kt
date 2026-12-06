package com.manxisuo.soundscape

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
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
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private val projectionManager by lazy {
        getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(10, 12, 23)
        window.navigationBarColor = android.graphics.Color.rgb(10, 12, 23)
        setContent {
            MaterialTheme {
                val frame by AudioVisualState.frames.collectAsState()
                var showAudioPermissionInfo by remember { mutableStateOf(false) }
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
                    if (granted) launcher.launch(projectionManager.createScreenCaptureIntent())
                }
                SoundscapeScreen(
                    frame = frame,
                    onStart = {
                        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            launcher.launch(projectionManager.createScreenCaptureIntent())
                        } else showAudioPermissionInfo = true
                    },
                    onStop = {
                        startService(Intent(this, PlaybackCaptureService::class.java).setAction(PlaybackCaptureService.ACTION_STOP))
                    }
                )
                if (showAudioPermissionInfo) {
                    AlertDialog(
                        onDismissRequest = { showAudioPermissionInfo = false },
                        title = { Text("允许感应系统播放音频") },
                        text = { Text("Android 将请求音频权限，以读取符合条件的应用播放流。声屿只分析本机音频特征，不打开麦克风，也不保存或上传声音。") },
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

@Composable
private fun SoundscapeScreen(frame: AudioFrame, onStart: () -> Unit, onStop: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "ambient motion")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
        label = "wave phase"
    )
    Box(Modifier.fillMaxSize().background(midnight)) {
        SoundCanvas(frame, phase, Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 25.dp, vertical = 25.dp),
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
                if (frame.active) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(teal))
                        Text("  正在感应", color = teal, fontSize = 12.sp)
                    }
                } else {
                    Text("声景 · 01", color = muted.copy(alpha = .78f), fontSize = 11.sp, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(if (frame.active) "让声音，慢慢显形" else "把听见的，变成风景", color = ivory, fontSize = 26.sp, fontWeight = FontWeight.Light, letterSpacing = 1.2.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(
                    if (frame.active && frame.level < .004f) "等待可捕获的音乐或视频声音…" else if (frame.active) "低音化作潮汐 · 高频散作星尘" else "一片随音乐呼吸的微光海面",
                    color = muted, fontSize = 13.sp, letterSpacing = .5.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(23.dp))
                if (frame.active) {
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                        BandPill("低频", frame.bass)
                        BandPill("律动", frame.body)
                        BandPill("星尘", frame.air)
                    }
                } else {
                    Text("仅分析设备内播放的音频 · 不使用麦克风", color = muted.copy(alpha = .74f), fontSize = 11.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(25.dp))
                Button(
                    onClick = if (frame.active) onStop else onStart,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (frame.active) Color(0xFF25283A) else Color(0xFFD4F2E8), contentColor = if (frame.active) ivory else Color(0xFF12221F)),
                    modifier = Modifier.fillMaxWidth(.70f).height(54.dp).shadow(if (frame.active) 0.dp else 14.dp, RoundedCornerShape(28.dp), ambientColor = teal.copy(alpha = .18f), spotColor = teal.copy(alpha = .18f))
                ) {
                    Text(if (frame.active) "结束聆听" else "开始感应", fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
                }
                Spacer(Modifier.height(14.dp))
                Text(if (frame.active) "由系统安全授权 · 随时可以停止" else "戴上耳机，或播放一段喜欢的音乐", color = muted.copy(alpha = .72f), fontSize = 11.sp)
            }
        }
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
private fun SoundCanvas(frame: AudioFrame, phase: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val pulse = frame.beat
        drawRect(Brush.verticalGradient(listOf(Color(0xFF101426), Color(0xFF101827), midnight), startY = 0f, endY = h))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF486A83).copy(alpha = .26f + frame.air * .12f), Color.Transparent), center = Offset(w * .52f, h * .45f), radius = w * .72f), radius = w * .72f, center = Offset(w * .52f, h * .45f))
        // Distant stars are deterministic and move only subtly with the music.
        val random = Random(19)
        repeat(82) { index ->
            val x = random.nextFloat() * w
            val y = random.nextFloat() * h * .65f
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
            val seed = Random(index * 71 + 13)
            val baseX = seed.nextFloat() * w
            val baseY = h * (.28f + seed.nextFloat() * .34f)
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
            val path = Path()
            val points = 80
            for (i in 0..points) {
                val x = w * i / points
                val t = i.toFloat() / points
                val swell = sin(t * 2.7f * PI.toFloat() + phase * (1 + layer) + phaseOffset)
                val ripple = sin(t * 7.4f * PI.toFloat() - phase * 2f + phaseOffset * 2f)
                val music = (frame.bass * 48f + frame.body * 36f + frame.air * 18f + pulse * 58f) * sin(t * 4f * PI.toFloat() + phase)
                val y = base + swell * amplitude * (1f + frame.bass * .45f) + ripple * amplitude * .24f + music
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.lineTo(w, h)
            path.lineTo(0f, h)
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = alpha), Color(0xFF111925).copy(alpha = .92f), midnight), startY = base - amplitude, endY = h))
            val crest = Path()
            for (i in 0..points) {
                val x = w * i / points
                val t = i.toFloat() / points
                val y = base + sin(t * 2.7f * PI.toFloat() + phase * (1 + layer) + phaseOffset) * amplitude * (1f + frame.bass * .65f) + sin(t * 7.4f * PI.toFloat() - phase * 2f + phaseOffset * 2f) * amplitude * (.24f + frame.air * .28f) + (frame.bass * 48f + frame.body * 36f + frame.air * 18f + pulse * 58f) * sin(t * 4f * PI.toFloat() + phase)
                if (i == 0) crest.moveTo(x, y) else crest.lineTo(x, y)
            }
            drawPath(crest, color.copy(alpha = alpha * .65f), style = Stroke(width = if (layer == 2) 1.8f else 1.1f, cap = StrokeCap.Round))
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
