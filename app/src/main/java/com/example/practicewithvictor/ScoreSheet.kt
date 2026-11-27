package com.example.practicewithvictor

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val Paper = Color(0xFFFFFCF4)
private val Ink = Color(0xFF252820)
private val ActiveInk = Color(0xFF0A593D)
private val ActiveBackground = Color(0xFFCDEADC)

@Composable
internal fun ScoreSheet(score: PracticeScore, beat: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val musicFont = remember(context) {
        Typeface.createFromAsset(context.assets, "fonts/NotoMusic-Regular.ttf")
    }
    val visibleCount = minOf(2, score.systems.size)
    val topIndex = score.topSystemIndex(beat, visibleCount)
    val scrollPosition by animateFloatAsState(
        targetValue = topIndex.toFloat(),
        animationSpec = if (beat < 0) snap() else tween(durationMillis = 280),
        label = "Score scroll"
    )
    val firstMeasure = score.systems[topIndex].first().startBeat / score.beatsPerMeasure + 1
    val lastMeasure = score.systems[topIndex + visibleCount - 1].last().startBeat / score.beatsPerMeasure + 1

    Surface(modifier = modifier, color = Paper, shape = MaterialTheme.shapes.medium) {
        Canvas(
            modifier = Modifier.fillMaxSize().semantics {
                contentDescription = "Sheet music, measures $firstMeasure through $lastMeasure"
            }
        ) {
            val lineHeight = size.height / visibleCount
            val space = minOf(12.dp.toPx(), lineHeight / 9f, size.width / 68f)
            if (space <= 0f) return@Canvas

            val firstVisibleIndex = scrollPosition.toInt()
            val lastVisibleIndex = minOf(firstVisibleIndex + visibleCount, score.systems.lastIndex)
            clipRect {
                for (index in firstVisibleIndex..lastVisibleIndex) {
                    val center = lineHeight * (index - scrollPosition + 0.5f)
                    drawSystem(score, score.systems[index], center, space, beat, musicFont)
                }
            }
        }
    }
}

private fun DrawScope.drawSystem(
    score: PracticeScore,
    measures: List<ScoreMeasure>,
    middle: Float,
    space: Float,
    beat: Int,
    musicFont: Typeface
) {
    val left = 1.5f * space
    val right = size.width - left
    val top = middle - 2f * space
    val bottom = middle + 2f * space
    val lineWidth = 0.11f * space
    for (line in 0..4) {
        val y = top + line * space
        drawLine(Ink, Offset(left, y), Offset(right, y), lineWidth)
    }

    val clef = "\uD834\uDD1E"
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ink.toArgb() }
    val bounds = Rect()
    paint.typeface = musicFont
    paint.textSize = 4f * space
    paint.getTextBounds(clef, 0, clef.length, bounds)
    paint.textSize *= 6.4f * space / bounds.height().coerceAtLeast(1)
    paint.getTextBounds(clef, 0, clef.length, bounds)
    drawContext.canvas.nativeCanvas.drawText(
        clef, left + 0.55f * space - bounds.left, bottom + 1.2f * space - bounds.bottom, paint
    )

    paint.textSize = 2.7f * space
    val sharp = "♯"
    paint.getTextBounds(sharp, 0, sharp.length, bounds)
    val sharpStaffSteps = listOf(8, 5, 9, 6, 3, 7, 4)
    repeat(score.sharps) { index ->
        val y = bottom - sharpStaffSteps[index] * space / 2f
        drawContext.canvas.nativeCanvas.drawText(
            sharp, left + (3.65f + index * 0.95f) * space, y - bounds.exactCenterY(), paint
        )
    }

    var measureLeft = left + (4.1f + score.sharps * 0.95f) * space
    val firstSystem = measures.first().startBeat == 0
    if (firstSystem) {
        paint.typeface = Typeface.create("serif", Typeface.BOLD)
        paint.textSize = 2.6f * space
        val canvas = drawContext.canvas.nativeCanvas
        canvas.drawText(score.beatsPerMeasure.toString(), measureLeft, middle, paint)
        canvas.drawText("4", measureLeft, bottom, paint)
        measureLeft += 1.9f * space
    }

    val weights = measures.map { measure -> 2f + measure.notes.sumOf { if (it.beats == 2) 1.35 else 1.0 }.toFloat() }
    val widthUnit = (right - measureLeft) / weights.sum()
    measures.forEachIndexed { index, measure ->
        val width = weights[index] * widthUnit
        val isFinal = measure.startBeat + score.beatsPerMeasure == score.totalBeats
        val barX = measureLeft + width
        drawLine(Ink, Offset(barX, top), Offset(barX, bottom), if (isFinal) 0.35f * space else lineWidth)
        if (isFinal) {
            drawLine(Ink, Offset(barX - 0.55f * space, top), Offset(barX - 0.55f * space, bottom), lineWidth)
        }

        val padding = 1.15f * space
        val noteWidth = (width - 2f * padding - if (isFinal) 0.55f * space else 0f) / measure.notes.size
        var noteBeat = measure.startBeat
        measure.notes.forEachIndexed { noteIndex, note ->
            val x = measureLeft + padding + (noteIndex + 0.5f) * noteWidth
            val y = bottom - note.staffStep * space / 2f
            drawScoreNote(note, x, y, space, beat in noteBeat until (noteBeat + note.beats))
            noteBeat += note.beats
        }
        measureLeft = barX
    }
}

private fun DrawScope.drawScoreNote(note: ScoreNote, x: Float, y: Float, space: Float, active: Boolean) {
    val center = Offset(x, y)
    val head = Size(1.32f * space, 0.84f * space)
    val headCorner = Offset(x - head.width / 2f, y - head.height / 2f)
    val color = if (active) ActiveInk else Ink
    if (active) {
        drawRoundRect(
            color = ActiveBackground,
            topLeft = Offset(x - space, y - 0.83f * space),
            size = Size(2f * space, 1.66f * space),
            cornerRadius = CornerRadius(0.6f * space)
        )
    }
    rotate(-17f, center) {
        if (note.beats == 2) {
            drawOval(Paper, headCorner, head)
            drawOval(color, headCorner, head, style = Stroke(0.19f * space))
        } else {
            drawOval(color, headCorner, head)
        }
    }
    val stemDirection = if (note.staffStep < 4) 1 else -1
    val stemX = x + stemDirection * 0.59f * space
    drawLine(color, Offset(stemX, y), Offset(stemX, y - stemDirection * 3.15f * space), 0.14f * space)
}
