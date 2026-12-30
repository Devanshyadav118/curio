/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.ui.seeker

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekerStateTest {
    // Test data
    private val intro = Segment("intro", start = 0f, end = 10f)
    private val main = Segment("main", start = 10f, end = 50f)
    private val outro = Segment("outro", start = 50f, end = 60f)
    private val segments = listOf(intro, main, outro)

    @Test
    fun `currentSegment property is initially unspecified`() {
        assertEquals(Segment.Unspecified, SeekerState().currentSegment)
    }

    @Test
    fun `currentSegment() with a value inside a segment returns that segment`() {
        val state = SeekerState()

        assertEquals(intro, state.currentSegment(5f, segments))
        assertEquals(main, state.currentSegment(30f, segments))
        assertEquals(outro, state.currentSegment(55f, segments))
    }

    @Test
    fun `currentSegment() with a value on a boundary returns the segment starting there`() {
        assertEquals(main, SeekerState().currentSegment(10f, segments))
        assertEquals(outro, SeekerState().currentSegment(50f, segments))
    }

    @Test
    fun `currentSegment() with a value after the last segment returns the last segment`() {
        assertEquals(outro, SeekerState().currentSegment(100f, segments))
    }

    @Test
    fun `currentSegment() with a value before the first segment returns unspecified`() {
        val late = listOf(Segment("late", start = 20f, end = 30f))

        assertEquals(Segment.Unspecified, SeekerState().currentSegment(5f, late))
    }

    @Test
    fun `currentSegment() with empty segments returns unspecified`() {
        assertEquals(Segment.Unspecified, SeekerState().currentSegment(5f, emptyList()))
    }

    @Test
    fun `currentSegment() with unsorted segments returns the correct segment`() {
        val unsorted = listOf(outro, intro, main)

        assertEquals(outro, SeekerState().currentSegment(55f, unsorted))
        assertEquals(main, SeekerState().currentSegment(30f, unsorted))
    }

    @Test
    fun `currentSegment() updates the currentSegment property`() {
        val state = SeekerState()

        state.currentSegment(30f, segments)
        assertEquals(main, state.currentSegment)

        state.currentSegment(-1f, segments)
        assertEquals(Segment.Unspecified, state.currentSegment)
    }

    @Test
    fun `drag deltas are forwarded to onDrag`() {
        val state = SeekerState()
        val deltas = mutableListOf<Float>()
        state.onDrag = { deltas += it }

        state.draggableState.dispatchRawDelta(12f)
        state.draggableState.dispatchRawDelta(-3f)

        assertEquals(listOf(12f, -3f), deltas)
    }

    @Test
    fun `drag deltas without onDrag are ignored`() {
        SeekerState().draggableState.dispatchRawDelta(12f)
    }

    @Test
    fun `drag deltas go to the latest onDrag`() {
        val state = SeekerState()
        val old = mutableListOf<Float>()
        val new = mutableListOf<Float>()
        state.onDrag = { old += it }
        state.onDrag = { new += it }

        state.draggableState.dispatchRawDelta(5f)

        assertEquals(emptyList<Float>(), old)
        assertEquals(listOf(5f), new)
    }
}
