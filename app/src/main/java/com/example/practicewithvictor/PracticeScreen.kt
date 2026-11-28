package com.example.practicewithvictor

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun PracticeScreen(
    score: PracticeScore,
    lifecycle: Lifecycle,
    playClick: (accent: Boolean) -> Boolean,
    stopClick: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var tempo by rememberSaveable { mutableIntStateOf(80) }
    var recordAudio by rememberSaveable { mutableStateOf(false) }
    var beat by remember { mutableIntStateOf(-score.beatsPerMeasure) }
    var session by remember { mutableStateOf<CompletableDeferred<Unit>?>(null) }
    var recordingReady by remember { mutableStateOf(false) }
    var savingRecording by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var countInAudioFailed by remember { mutableStateOf(false) }
    val running = session != null

    if (running) {
        DisposableEffect(view) {
            val previouslyKeptOn = view.keepScreenOn
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = previouslyKeptOn }
        }
    }

    fun stop() {
        session?.complete(Unit)
        stopClick()
    }

    fun start() {
        if (session != null) return
        val tempoForTake = tempo
        val shouldRecord = recordAudio
        val stopped = CompletableDeferred<Unit>()
        session = stopped
        countInAudioFailed = false
        recordingReady = !shouldRecord
        notice = null
        beat = -score.beatsPerMeasure
        scope.launch {
            val playing = CompletableDeferred<Unit>()
            val ready = CompletableDeferred<Boolean>()
            val recording = if (shouldRecord) async<Result<String?>>(Dispatchers.IO) {
                try {
                    Result.success(recordPracticeAudio(context, ready, playing, stopped))
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("PracticeRecording", "Could not record or publish the take", error)
                    Result.failure(error)
                } finally {
                    ready.complete(false)
                }
            } else null

            try {
                if (recording != null) recordingReady = ready.await()
                if (recordingReady && !stopped.isCompleted) {
                    val start = SystemClock.elapsedRealtime()
                    for (nextBeat in -score.beatsPerMeasure..score.totalBeats) {
                        val index = nextBeat + score.beatsPerMeasure
                        val deadline = start + index * 60_000L / tempoForTake
                        val wait = deadline - SystemClock.elapsedRealtime()
                        if (wait > 0) withTimeoutOrNull(wait) { stopped.await() }
                        if (stopped.isCompleted || recording?.isCompleted == true) break
                        beat = nextBeat
                        if (nextBeat == 0) playing.complete(Unit)
                        if (nextBeat < 0 && !playClick(index == 0)) countInAudioFailed = true
                    }
                }
                stopped.complete(Unit)
                if (beat != score.totalBeats) beat = -score.beatsPerMeasure
                if (recording != null) {
                    savingRecording = playing.isCompleted
                    notice = recording.await().fold(
                        onSuccess = { name -> if (name != null) "WAV saved in Music" else null },
                        onFailure = {
                            if (recordingReady) "Couldn’t save recording" else "Microphone unavailable"
                        }
                    )
                }
            } finally {
                stopped.complete(Unit)
                savingRecording = false
                session = null
            }
        }
    }

    val requestMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            start()
        } else {
            notice = "Allow microphone in Settings"
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stop()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            stop()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = score.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontFamily = FontFamily.Serif
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Violin • A major", style = MaterialTheme.typography.bodyMedium)
                    FilterChip(
                        selected = recordAudio,
                        onClick = {
                            recordAudio = !recordAudio
                            notice = null
                        },
                        enabled = !running,
                        label = { Text("Record audio") }
                    )
                }
            }

            ScoreSheet(
                score = score,
                beat = beat,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { tempo -= 5 },
                        enabled = !running && tempo > 40,
                        modifier = Modifier.semantics { contentDescription = "Decrease tempo" }
                    ) { Text("−") }
                    Text("$tempo BPM", style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(
                        onClick = { tempo += 5 },
                        enabled = !running && tempo < 160,
                        modifier = Modifier.semantics { contentDescription = "Increase tempo" }
                    ) { Text("+") }
                }

                val status = when {
                    savingRecording -> "Saving WAV…"
                    running && !recordingReady -> "Opening microphone…"
                    running && countInAudioFailed && beat < 0 -> "Audio unavailable · Count in ${beat + score.beatsPerMeasure + 1}/${score.beatsPerMeasure}"
                    running && beat < 0 -> "Count in ${beat + score.beatsPerMeasure + 1}/${score.beatsPerMeasure}"
                    running && recordAudio -> "REC · M${beat / score.beatsPerMeasure + 1} · Beat ${beat % score.beatsPerMeasure + 1}"
                    running -> "Measure ${beat / score.beatsPerMeasure + 1} · Beat ${beat % score.beatsPerMeasure + 1}"
                    notice != null -> notice.orEmpty()
                    beat == score.totalBeats -> "Exercise complete"
                    else -> "${score.beatsPerMeasure}-beat count-in"
                }
                Text(status, style = MaterialTheme.typography.bodyMedium)

                Button(enabled = !savingRecording, onClick = {
                    if (running) {
                        stop()
                    } else if (recordAudio && ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        requestMicrophone.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        start()
                    }
                }) {
                    Text(if (running) "Stop" else "Start")
                }
            }
        }
    }
}
