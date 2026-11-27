package com.example.practicewithvictor

import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

internal data class ScoreNote(val staffStep: Int, val beats: Int)
internal data class ScoreMeasure(val startBeat: Int, val notes: List<ScoreNote>)

internal data class PracticeScore(
    val title: String,
    val beatsPerMeasure: Int,
    val sharps: Int,
    val systems: List<List<ScoreMeasure>>,
    val totalBeats: Int
) {
    fun visibleSystems(beat: Int): List<List<ScoreMeasure>> {
        val current = systems.indexOfLast { it.first().startBeat <= beat }.coerceAtLeast(0)
        return systems.drop(current.coerceAtMost((systems.lastIndex - 1).coerceAtLeast(0))).take(2)
    }
}

// Reads the single-part, treble-clef quarter- and half-note subset used by the bundled exercise.
internal fun readPracticeScore(input: InputStream): PracticeScore {
    val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input).documentElement
    val measures = root.child("part").children("measure")
    val attributes = measures.first().child("attributes")
    val divisions = attributes.child("divisions").textContent.toInt()
    val time = attributes.child("time")
    require(time.child("beat-type").textContent == "4")
    val beatsPerMeasure = time.child("beats").textContent.toInt()
    val sharps = attributes.child("key").child("fifths").textContent.toInt()

    var startBeat = 0
    val systems = mutableListOf(mutableListOf<ScoreMeasure>())
    for (measure in measures) {
        if (measure.children("print").any { it.getAttribute("new-system") == "yes" }) {
            systems.add(mutableListOf())
        }
        val notes = measure.children("note").map { note ->
            val pitch = note.child("pitch")
            val step = "CDEFGAB".indexOf(pitch.child("step").textContent.single())
            val octave = pitch.child("octave").textContent.toInt()
            val duration = note.child("duration").textContent.toInt()
            require(step >= 0 && duration % divisions == 0)
            val beats = duration / divisions
            require(beats == 1 || beats == 2)
            ScoreNote(staffStep = (octave - 4) * 7 + step - 2, beats = beats)
        }
        require(notes.sumOf { it.beats } == beatsPerMeasure)
        systems.last().add(ScoreMeasure(startBeat, notes))
        startBeat += beatsPerMeasure
    }

    return PracticeScore(
        title = root.child("work").child("work-title").textContent,
        beatsPerMeasure = beatsPerMeasure,
        sharps = sharps,
        systems = systems,
        totalBeats = startBeat
    )
}

private fun Element.children(name: String): List<Element> =
    (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }
        .filter { it.tagName == name }

private fun Element.child(name: String): Element = children(name).single()
