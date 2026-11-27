package com.example.practicewithvictor

import android.os.SystemClock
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun PracticeScreen(
    score: PracticeScore,
    lifecycle: Lifecycle,
    playClick: (accent: Boolean) -> Boolean,
    stopClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tempo by rememberSaveable { mutableIntStateOf(80) }
    var beat by remember { mutableIntStateOf(-score.beatsPerMeasure) }
    var session by remember { mutableStateOf<Job?>(null) }
    var countInAudioFailed by remember { mutableStateOf(false) }
    val running = session != null

    fun stop() {
        session?.cancel()
        session = null
        beat = -score.beatsPerMeasure
        stopClick()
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
                Text("Violin • A major", style = MaterialTheme.typography.bodyMedium)
            }

            ScoreSheet(
                score = score,
                beat = if (running) beat else -1,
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
                    running && countInAudioFailed && beat < 0 -> "Audio unavailable · Count in ${beat + score.beatsPerMeasure + 1}/${score.beatsPerMeasure}"
                    running && beat < 0 -> "Count in ${beat + score.beatsPerMeasure + 1}/${score.beatsPerMeasure}"
                    running -> "Measure ${beat / score.beatsPerMeasure + 1} · Beat ${beat % score.beatsPerMeasure + 1}"
                    beat == score.totalBeats -> "Exercise complete"
                    else -> "${score.beatsPerMeasure}-beat count-in"
                }
                Text(status, style = MaterialTheme.typography.bodyMedium)

                Button(onClick = {
                    if (running) {
                        stop()
                    } else {
                        val tempoForTake = tempo
                        countInAudioFailed = false
                        beat = -score.beatsPerMeasure
                        session = scope.launch {
                            val start = SystemClock.elapsedRealtime()
                            for (nextBeat in -score.beatsPerMeasure..score.totalBeats) {
                                val index = nextBeat + score.beatsPerMeasure
                                val deadline = start + index * 60_000L / tempoForTake
                                delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                                beat = nextBeat
                                if (nextBeat < 0 && !playClick(index == 0)) {
                                    countInAudioFailed = true
                                }
                            }
                            session = null
                        }
                    }
                }) {
                    Text(if (running) "Stop" else "Start")
                }
            }
        }
    }
}
