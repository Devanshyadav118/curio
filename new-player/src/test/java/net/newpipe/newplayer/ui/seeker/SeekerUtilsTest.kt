/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.ui.seeker

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class SeekerUtilsTest {
    // Test data
    private val width = 1000f
    private val unitRange = 0f..1f
    private val offsetRange = 10f..30f

    // region: valueToPx()
    @Test
    fun `valueToPx() with range bounds returns track edges`() {
        assertEquals(0f, valueToPx(0f, width, unitRange), TOLERANCE)
        assertEquals(500f, valueToPx(0.5f, width, unitRange), TOLERANCE)
        assertEquals(width, valueToPx(1f, width, unitRange), TOLERANCE)
    }

    @Test
    fun `valueToPx() with a range not starting at zero returns offset pixels`() {
        assertEquals(0f, valueToPx(10f, width, offsetRange), TOLERANCE)
        assertEquals(250f, valueToPx(15f, width, offsetRange), TOLERANCE)
        assertEquals(width, valueToPx(30f, width, offsetRange), TOLERANCE)
    }

    @Test
    fun `valueToPx() with a value outside the range returns the clamped edge`() {
        assertEquals(0f, valueToPx(-5f, width, unitRange), TOLERANCE)
        assertEquals(width, valueToPx(5f, width, unitRange), TOLERANCE)
        assertEquals(0f, valueToPx(0f, width, offsetRange), TOLERANCE)
        assertEquals(width, valueToPx(100f, width, offsetRange), TOLERANCE)
    }

    @Test
    fun `valueToPx() with zero width returns zero`() {
        assertEquals(0f, valueToPx(0.5f, 0f, unitRange), TOLERANCE)
    }

    @Test
    fun `valueToPx() increases as the value increases`() {
        var previous = valueToPx(0f, width, unitRange)
        var value = 0.01f
        while (value <= 1f) {
            val px = valueToPx(value, width, unitRange)
            assert(px > previous) { "not increasing at $value: $px <= $previous" }
            previous = px
            value += 0.01f
        }
    }
    // endregion

    // region: pxToValue()
    @Test
    fun `pxToValue() with track edges returns range bounds`() {
        assertEquals(0f, pxToValue(0f, width, unitRange), TOLERANCE)
        assertEquals(0.5f, pxToValue(500f, width, unitRange), TOLERANCE)
        assertEquals(1f, pxToValue(width, width, unitRange), TOLERANCE)
        assertEquals(10f, pxToValue(0f, width, offsetRange), TOLERANCE)
        assertEquals(25f, pxToValue(750f, width, offsetRange), TOLERANCE)
    }

    @Test
    fun `pxToValue() with a position past the track returns the clamped bound`() {
        assertEquals(10f, pxToValue(-200f, width, offsetRange), TOLERANCE)
        assertEquals(30f, pxToValue(width + 200f, width, offsetRange), TOLERANCE)
    }

    @Test
    fun `pxToValue() of valueToPx() returns the original value`() {
        var value = offsetRange.start
        while (value <= offsetRange.endInclusive) {
            val px = valueToPx(value, width, offsetRange)
            assertEquals(value, pxToValue(px, width, offsetRange), TOLERANCE)
            value += 0.5f
        }
    }
    // endregion

    // region: segmentToPxValues()
    @Test
    fun `segmentToPxValues() returns start and end in pixels`() {
        val segments = listOf(Segment("intro", start = 10f, end = 15f, color = Color.Red))

        val result = segmentToPxValues(segments, offsetRange, width)

        assertEquals(listOf(SegmentPxs("intro", 0f, 250f, Color.Red)), result)
    }

    @Test
    fun `segmentToPxValues() with unsorted segments returns them sorted by start`() {
        val outro = Segment("outro", start = 25f, end = 30f)
        val intro = Segment("intro", start = 10f, end = 12f)

        val result = segmentToPxValues(listOf(outro, intro), offsetRange, width)

        assertEquals(listOf("intro", "outro"), result.map { it.name })
        assertEquals(0f, result[0].startPx, TOLERANCE)
        assertEquals(100f, result[0].endPx, TOLERANCE)
        assertEquals(750f, result[1].startPx, TOLERANCE)
        assertEquals(width, result[1].endPx, TOLERANCE)
    }

    @Test
    fun `segmentToPxValues() with duplicate segments returns each once`() {
        val intro = Segment("intro", start = 10f, end = 12f)

        val result = segmentToPxValues(listOf(intro, intro), offsetRange, width)

        assertEquals(listOf("intro"), result.map { it.name })
    }

    @Test
    fun `segmentToPxValues() with empty segments returns empty`() {
        assertEquals(emptyList<SegmentPxs>(), segmentToPxValues(emptyList(), unitRange, width))
    }
    // endregion

    // region: chapterSegmentToPxValues()
    @Test
    fun `chapterSegmentToPxValues() ends each chapter where the next one starts`() {
        val chapters =
            listOf(
                ChapterSegment("c3", start = 25f),
                ChapterSegment("c1", start = 10f),
                ChapterSegment("c2", start = 20f),
            )

        val result = chapterSegmentToPxValues(chapters, offsetRange, width)

        assertEquals(listOf("c1", "c2", "c3"), result.map { it.name })
        assertEquals(0f, result[0].startPx, TOLERANCE)
        assertEquals(500f, result[0].endPx, TOLERANCE)
        assertEquals(500f, result[1].startPx, TOLERANCE)
        assertEquals(750f, result[1].endPx, TOLERANCE)
        assertEquals(750f, result[2].startPx, TOLERANCE)
    }

    @Test
    fun `chapterSegmentToPxValues() extends the last chapter to the end of the track`() {
        val chapters = listOf(ChapterSegment("only", start = 15f, color = Color.Blue))

        val result = chapterSegmentToPxValues(chapters, offsetRange, width)

        assertEquals(listOf(SegmentPxs("only", 250f, width, Color.Blue)), result)
    }

    @Test
    fun `chapterSegmentToPxValues() with fractions returns matching pixels`() {
        val durationMs = 720_000f // 12:00
        val chapters = listOf(
            ChapterSegment("Intro", start = 105_000f / durationMs), // 1:45
            ChapterSegment("Main", start = 290_000f / durationMs), // 4:50
            ChapterSegment("Outro", start = 550_000f / durationMs), // 9:10
        )

        val result = chapterSegmentToPxValues(chapters, unitRange, width)

        assertEquals(145.833f, result[0].startPx, TOLERANCE)
        assertEquals(402.778f, result[1].startPx, TOLERANCE)
        assertEquals(763.889f, result[2].startPx, TOLERANCE)
    }

    @Test
    fun `chapterSegmentToPxValues() with duplicate chapters returns each once`() {
        val chapter = ChapterSegment("c1", start = 10f)

        val result = chapterSegmentToPxValues(listOf(chapter, chapter), offsetRange, width)

        assertEquals(1, result.size)
        assertEquals(width, result[0].endPx, TOLERANCE)
    }

    @Test
    fun `chapterSegmentToPxValues() with empty chapters returns empty`() {
        assertEquals(
            emptyList<SegmentPxs>(),
            chapterSegmentToPxValues(emptyList(), unitRange, width),
        )
    }
    // endregion

    @Test
    fun `rtlAware() mirrors the value only in right to left layouts`() {
        assertEquals(200f, rtlAware(200f, width, isRtl = false), TOLERANCE)
        assertEquals(800f, rtlAware(200f, width, isRtl = true), TOLERANCE)
        assertEquals(width, rtlAware(0f, width, isRtl = true), TOLERANCE)
        assertEquals(0f, rtlAware(width, width, isRtl = true), TOLERANCE)
    }

    @Test
    fun `lerp() with a fraction between zero and one interpolates`() {
        assertEquals(2f, lerp(2f, 6f, 0f), TOLERANCE)
        assertEquals(4f, lerp(2f, 6f, 0.5f), TOLERANCE)
        assertEquals(6f, lerp(2f, 6f, 1f), TOLERANCE)
        assertEquals(5f, lerp(10f, 0f, 0.5f), TOLERANCE)
    }

    @Test
    fun `lerp() with a fraction outside zero to one extrapolates`() {
        assertEquals(0f, lerp(2f, 6f, -0.5f), TOLERANCE)
        assertEquals(8f, lerp(2f, 6f, 1.5f), TOLERANCE)
    }

    companion object {
        private const val TOLERANCE = 0.001f
    }
}
