package com.nathancameron.habit.ui.form

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.nathancameron.habit.domain.form.FormCoach
import com.nathancameron.habit.domain.form.FormSpec
import com.nathancameron.habit.domain.form.Joint
import com.nathancameron.habit.domain.form.Point
import com.nathancameron.habit.domain.form.PoseFrame
import com.nathancameron.habit.domain.form.RepResult
import com.nathancameron.habit.domain.form.SetSummary
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.ui.theme.Accent
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Mint
import java.util.Locale
import java.util.concurrent.Executors

/** What a finished form check hands back: which set it was for, the reps and the score. */
data class FormCheckResult(val setIndex: Int?, val reps: Int, val score: Int)

private data class Live(
    val points: Map<Joint, Point> = emptyMap(),
    val imageW: Int = 1,
    val imageH: Int = 1,
    val mirrored: Boolean = true,
    val visible: Boolean = false,
    val ready: Boolean = false,
    val reps: List<RepResult> = emptyList(),
)

private val ML_KIT_JOINTS = mapOf(
    PoseLandmark.LEFT_SHOULDER to Joint.L_SHOULDER, PoseLandmark.RIGHT_SHOULDER to Joint.R_SHOULDER,
    PoseLandmark.LEFT_ELBOW to Joint.L_ELBOW, PoseLandmark.RIGHT_ELBOW to Joint.R_ELBOW,
    PoseLandmark.LEFT_WRIST to Joint.L_WRIST, PoseLandmark.RIGHT_WRIST to Joint.R_WRIST,
    PoseLandmark.LEFT_HIP to Joint.L_HIP, PoseLandmark.RIGHT_HIP to Joint.R_HIP,
    PoseLandmark.LEFT_KNEE to Joint.L_KNEE, PoseLandmark.RIGHT_KNEE to Joint.R_KNEE,
    PoseLandmark.LEFT_ANKLE to Joint.L_ANKLE, PoseLandmark.RIGHT_ANKLE to Joint.R_ANKLE,
)

private val BONES = listOf(
    Joint.L_SHOULDER to Joint.R_SHOULDER, Joint.L_HIP to Joint.R_HIP,
    Joint.L_SHOULDER to Joint.L_ELBOW, Joint.L_ELBOW to Joint.L_WRIST, Joint.R_SHOULDER to Joint.R_ELBOW, Joint.R_ELBOW to Joint.R_WRIST,
    Joint.L_SHOULDER to Joint.L_HIP, Joint.R_SHOULDER to Joint.R_HIP,
    Joint.L_HIP to Joint.L_KNEE, Joint.L_KNEE to Joint.L_ANKLE, Joint.R_HIP to Joint.R_KNEE, Joint.R_KNEE to Joint.R_ANKLE,
)

/**
 * Live form check: the camera watches you side-on, counts reps and scores each one. Pose detection
 * runs on the phone; frames are analysed and thrown away, nothing is recorded or uploaded.
 *
 * [sets] > 0 when opened from a workout, so the result can fill a set; 0 when practising.
 */
@Composable
fun FormCheckScreen(
    spec: FormSpec,
    sets: Int,
    firstUncheckedSet: Int,
    onResult: (FormCheckResult) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var attempt by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf<SetSummary?>(null) }
    BackHandler(onBack = onClose)

    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        when {
            !granted -> PermissionAsk(spec, onAllow = { ask.launch(Manifest.permission.CAMERA) }, onClose = onClose)
            summary != null -> SummaryView(
                spec = spec, summary = summary!!, sets = sets, defaultSet = firstUncheckedSet,
                onSave = { setIndex ->
                    val s = summary!!
                    onResult(FormCheckResult(setIndex, s.fullReps, s.score ?: 0))
                    onClose()
                },
                onRetry = { summary = null; attempt++ },
                onClose = onClose,
            )
            else -> androidx.compose.runtime.key(attempt) { LiveCamera(spec, onFinish = { summary = it }, onClose = onClose) }
        }
    }
}

@Composable
private fun PermissionAsk(spec: FormSpec, onAllow: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text("🎥", fontSize = 48.sp)
        Text("Check your form", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
        Text(
            "The camera watches your reps and scores each one. It all runs on this phone: nothing is recorded or uploaded.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(spec.setup, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Allow camera", fontWeight = FontWeight.Bold) }
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Not now") }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun LiveCamera(spec: FormSpec, onFinish: (SetSummary) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coach = remember { FormCoach(spec) }
    var live by remember { mutableStateOf(Live()) }
    var front by remember { mutableStateOf(true) }
    var voice by remember { mutableStateOf(true) }
    val voiceOn = androidx.compose.runtime.rememberUpdatedState(voice)

    // Keep the screen awake while you train.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Spoken cues.
    val tts = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.UK
                tts.value = engine
            }
        }
        onDispose { engine?.stop(); engine?.shutdown() }
    }

    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val detector = remember {
        PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build())
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { detector.close(); executor.shutdown() } }

    DisposableEffect(front, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val mirrored = front
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { proxy: ImageProxy ->
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                val rotation = proxy.imageInfo.rotationDegrees
                val (w, h) = if (rotation == 90 || rotation == 270) proxy.height to proxy.width else proxy.width to proxy.height
                detector.process(InputImage.fromMediaImage(media, rotation))
                    .addOnSuccessListener { pose ->
                        val points = ML_KIT_JOINTS.mapNotNull { (type, joint) ->
                            pose.getPoseLandmark(type)?.let { lm -> joint to Point(lm.position.x, lm.position.y, lm.inFrameLikelihood) }
                        }.toMap()
                        val frame = PoseFrame(SystemClock.elapsedRealtime(), points)
                        val finished = coach.onFrame(frame)
                        live = Live(points, w, h, mirrored, coach.canSee(frame), coach.ready, coach.reps)
                        finished?.let { (_, words) -> if (voiceOn.value) tts.value?.speak(words, TextToSpeech.QUEUE_FLUSH, null, "rep") }
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { providerFuture.get().unbindAll() } }
    }

    val lastRep = live.reps.lastOrNull()
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Skeleton(live, bad = lastRep?.faults?.isNotEmpty() == true)

        // Top: exercise, rep count and the last rep's verdict.
        Column(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(Program.exercises[spec.exerciseId]?.name ?: "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                "${live.reps.count { it.full }}",
                color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Black,
            )
            Text("reps", color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(8.dp))
            val (message, good) = when {
                !live.visible -> "Step into view: ${spec.setup.substringBefore(',').lowercase()}" to false
                !live.ready -> "Get into your start position" to true
                lastRep == null -> "Go! Slow and controlled." to true
                !lastRep.full -> spec.rangeCue to false
                lastRep.faults.isEmpty() -> "Rep ${lastRep.number}: ${lastRep.score}. Clean!" to true
                else -> "Rep ${lastRep.number}: ${lastRep.score}. ${lastRep.faults.first().cue}" to false
            }
            Text(
                message,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (good) Color(0xCC00755C) else Color(0xCCC0392B))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }

        // Bottom controls.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { front = !front }) { Text(if (front) "Use back camera" else "Use front camera") }
                FilledTonalButton(onClick = { voice = !voice }) { Text(if (voice) "🔊 Voice on" else "🔇 Voice off") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) { Text("Cancel", color = Color.White) }
                Button(onClick = { onFinish(coach.summary()) }, modifier = Modifier.weight(2f).height(52.dp)) {
                    Text("Finish set", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Skeleton(live: Live, bad: Boolean) {
    val color = if (bad) Coral else Mint
    Canvas(Modifier.fillMaxSize()) {
        if (live.points.isEmpty()) return@Canvas
        // The preview fills the screen and crops (FILL_CENTER); map image pixels the same way.
        val scale = maxOf(size.width / live.imageW, size.height / live.imageH)
        val dx = (size.width - live.imageW * scale) / 2
        val dy = (size.height - live.imageH * scale) / 2
        fun at(p: Point): Offset {
            val x = if (live.mirrored) live.imageW - p.x else p.x
            return Offset(dx + x * scale, dy + p.y * scale)
        }
        BONES.forEach { (a, b) ->
            val pa = live.points[a]; val pb = live.points[b]
            if (pa != null && pb != null && pa.confidence > 0.5f && pb.confidence > 0.5f) {
                drawLine(color, at(pa), at(pb), strokeWidth = 10f, cap = StrokeCap.Round)
            }
        }
        live.points.values.filter { it.confidence > 0.5f }.forEach { drawCircle(Color.White, radius = 12f, center = at(it)) }
    }
}

@Composable
private fun SummaryView(
    spec: FormSpec,
    summary: SetSummary,
    sets: Int,
    defaultSet: Int,
    onSave: (Int?) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
) {
    var setIndex by remember { mutableIntStateOf(defaultSet.coerceIn(0, (sets - 1).coerceAtLeast(0))) }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(Program.exercises[spec.exerciseId]?.name ?: "", style = MaterialTheme.typography.titleMedium)
        val score = summary.score
        Text(
            if (score == null) "No reps" else "$score",
            fontSize = 80.sp, fontWeight = FontWeight.Black,
            color = when {
                score == null -> MaterialTheme.colorScheme.onSurface
                score >= 85 -> Accent.mint
                score >= 60 -> Accent.sun
                else -> Accent.coral
            },
        )
        Text("Form score out of 100", style = MaterialTheme.typography.bodyMedium)
        Text(
            "${summary.fullReps} full rep${if (summary.fullReps == 1) "" else "s"}" +
                if (summary.halfReps > 0) " · ${summary.halfReps} half rep${if (summary.halfReps == 1) "" else "s"}" else "",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        )
        Text(summary.tip, style = MaterialTheme.typography.bodyLarge)
        if (summary.faultCounts.isNotEmpty()) {
            Text("What came up", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            summary.faultCounts.entries.sortedByDescending { it.value }.forEach { (fault, n) ->
                Text("• ${fault.cue} (${n}×)", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (sets > 0 && summary.fullReps > 0) {
            Text("Log this as", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0 until sets).forEach { i ->
                    FilterChip(selected = setIndex == i, onClick = { setIndex = i }, label = { Text("Set ${i + 1}") })
                }
            }
            Button(onClick = { onSave(setIndex) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Log ${summary.fullReps} reps to set ${setIndex + 1}", fontWeight = FontWeight.Bold)
            }
        } else if (summary.fullReps > 0) {
            Button(onClick = { onSave(null) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Done", fontWeight = FontWeight.Bold) }
        }
        OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Try another set") }
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        Spacer(Modifier.width(1.dp))
    }
}
