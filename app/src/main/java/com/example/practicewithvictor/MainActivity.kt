package com.example.practicewithvictor

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.practicewithvictor.ui.theme.PracticeWithVictorTheme

class MainActivity : ComponentActivity() {
    private var metronome: ToneGenerator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC

        val score = assets.open("scores/twinkle_a_major.musicxml").use(::readPracticeScore)
        metronome = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 75) }.getOrNull()

        setContent {
            PracticeWithVictorTheme {
                PracticeScreen(
                    score = score,
                    lifecycle = lifecycle,
                    playClick = { accent ->
                        val tone = if (accent) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP
                        metronome?.startTone(tone, 65) ?: false
                    },
                    stopClick = { metronome?.stopTone() }
                )
            }
        }
    }

    override fun onDestroy() {
        metronome?.release()
        metronome = null
        super.onDestroy()
    }
}
