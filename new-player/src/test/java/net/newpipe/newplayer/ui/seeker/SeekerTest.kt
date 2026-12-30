/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.ui.seeker

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SeekerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val seekerTag = "seeker"

    // region: Tap
    @Test
    fun `Seeker tapped at the center changes value to half`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput { click(center) }

        assertEquals(0.5f, value, 0.01f)
    }

    @Test
    fun `Seeker tap calls onValueChangeFinished once`() {
        var finishedCalls = 0

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = 0f,
                onValueChange = {},
                onValueChangeFinished = { finishedCalls++ },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput { click(center) }

        assertEquals(1, finishedCalls)
    }

    @Test
    fun `Seeker tapped while disabled does not change the value`() {
        var value by mutableFloatStateOf(0f)
        var finishedCalls = 0

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
                onValueChangeFinished = { finishedCalls++ },
                enabled = false,
            )
        }

        composeRule.onNodeWithTag(seekerTag).assertIsNotEnabled()
        composeRule.onNodeWithTag(seekerTag).performTouchInput { click(center) }

        assertEquals(0f, value, 0.01f)
        assertEquals(0, finishedCalls)
    }

    @Test
    fun `Seeker tapped at 25 percent from the left in LTR changes value to 25 percent`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput {
                val thumbRadius = SeekerDefaults.ThumbRadius.toPx()
                val trackWidth = width - thumbRadius * 2

                click(Offset(thumbRadius + trackWidth * 0.25f, centerY))
            }

        assertEquals(0.25f, value, 0.01f)
    }

    @Test
    fun `Seeker tapped at 25 percent from the left in RTL changes value to 75 percent`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Seeker(
                    modifier = Modifier.testTag(seekerTag).width(300.dp),
                    value = value,
                    onValueChange = { value = it },
                )
            }
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput {
                val thumbRadius = SeekerDefaults.ThumbRadius.toPx()
                val trackWidth = width - thumbRadius * 2

                click(Offset(thumbRadius + trackWidth * 0.25f, centerY))
            }

        assertEquals(0.75f, value, 0.01f)
    }

    @Test
    fun `Seeker tapped on the left edge changes value to the start`() {
        var value by mutableFloatStateOf(0.5f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput { click(centerLeft) }

        assertEquals(0f, value, 0.01f)
    }

    @Test
    fun `Seeker tapped on the right edge changes value to the end`() {
        var value by mutableFloatStateOf(0.5f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput { click(centerRight) }

        assertEquals(1f, value, 0.01f)
    }
    // endregion

    // region: Drag
    @Test
    fun `Seeker dragged from the start to 30 percent changes value to 30 percent`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput {
                val thumbRadius = SeekerDefaults.ThumbRadius.toPx()
                val trackStart = thumbRadius
                val trackWidth = width - thumbRadius * 2

                val touchSlop = viewConfiguration.touchSlop

                swipe(
                    start = Offset(trackStart, centerY),
                    end = Offset(trackStart + trackWidth * 0.3f + touchSlop, centerY),
                )
            }

        assertEquals(0.3f, value, 0.003f)
    }

    @Test
    fun `Seeker dragged in RTL from the start to 30 percent changes value to 30 percent`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Seeker(
                    modifier = Modifier.testTag(seekerTag).width(300.dp),
                    value = value,
                    onValueChange = { value = it },
                )
            }
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput {
                // In RTL the track starts on the right, one thumb radius inside the seeker.
                val thumbRadius = SeekerDefaults.ThumbRadius.toPx()
                val trackStart = width - thumbRadius
                val trackWidth = width - thumbRadius * 2

                // A drag only starts after the touch slop, so move that much further.
                val touchSlop = viewConfiguration.touchSlop

                swipe(
                    start = Offset(trackStart, centerY),
                    end = Offset(trackStart - trackWidth * 0.3f - touchSlop, centerY),
                )
            }

        assertEquals(0.3f, value, 0.003f)
    }

    @Test
    fun `Seeker dragged twice starts the second drag where it is pressed`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput {
                val thumbRadius = SeekerDefaults.ThumbRadius.toPx()
                val trackStart = thumbRadius
                val trackWidth = width - thumbRadius * 2
                val touchSlop = viewConfiguration.touchSlop

                // First drag: 0% to 30%.
                swipe(
                    start = Offset(trackStart, centerY),
                    end = Offset(trackStart + trackWidth * 0.3f + touchSlop, centerY),
                )

                // Second drag a second later: pressed at 60%, moved by 10%.
                advanceEventTime(1_000)
                val secondStart = trackStart + trackWidth * 0.6f
                swipe(
                    start = Offset(secondStart, centerY),
                    end = Offset(secondStart + trackWidth * 0.1f + touchSlop, centerY),
                )
            }

        assertEquals(0.7f, value, 0.003f)
    }

    @Test
    fun `Seeker dragged past the end changes value to the end`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput { swipe(start = center, end = Offset(width * 2f, centerY)) }

        assertEquals(1f, value, 0.01f)
    }

    @Test
    fun `Seeker drag release calls onValueChangeFinished once`() {
        var value by mutableFloatStateOf(0f)
        var finishedCalls = 0

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
                onValueChangeFinished = { finishedCalls++ },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput { swipeRight() }

        assertEquals(1, finishedCalls)
    }

    @Test
    fun `Seeker dragged while disabled does not change the value`() {
        var value by mutableFloatStateOf(0f)
        var finishedCalls = 0

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
                onValueChangeFinished = { finishedCalls++ },
                enabled = false,
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performTouchInput { swipeRight() }

        assertEquals(0f, value, 0.01f)
        assertEquals(0, finishedCalls)
    }
    // endregion

    // region: Accessibility
    @Test
    fun `Seeker exposes its value as progress semantics`() {
        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = 0.3f,
                onValueChange = {},
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .assertRangeInfoEquals(ProgressBarRangeInfo(0.3f, 0f..1f))
    }

    @Test
    fun `Seeker set by accessibility changes the value`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.7f) }

        assertEquals(0.7f, value, 0.01f)
    }

    @Test
    fun `Seeker set by accessibility calls onValueChangeFinished once`() {
        var finishedCalls = 0

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = 0f,
                onValueChange = {},
                onValueChangeFinished = { finishedCalls++ },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.7f) }

        assertEquals(1, finishedCalls)
    }

    @Test
    fun `Seeker set by accessibility outside the range changes value to the end`() {
        var value by mutableFloatStateOf(0f)

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = value,
                onValueChange = { value = it },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.5f) }

        assertEquals(1f, value, 0.01f)
    }

    @Test
    fun `Seeker set by accessibility to the current value calls no callbacks`() {
        var changeCalls = 0
        var finishedCalls = 0

        composeRule.setContent {
            Seeker(
                modifier = Modifier.testTag(seekerTag).width(300.dp),
                value = 0.3f,
                onValueChange = { changeCalls++ },
                onValueChangeFinished = { finishedCalls++ },
            )
        }

        composeRule
            .onNodeWithTag(seekerTag)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.3f) }

        assertEquals(0, changeCalls)
        assertEquals(0, finishedCalls)
    }
    // endregion

    @Test
    fun `Seeker with a segment outside the range throws`() {
        assertThrows(IllegalArgumentException::class.java) {
            composeRule.setContent {
                Seeker(
                    value = 0f,
                    onValueChange = {},
                    segments = listOf(Segment("outside", start = 2f, end = 3f)),
                )
            }
        }
    }
}
