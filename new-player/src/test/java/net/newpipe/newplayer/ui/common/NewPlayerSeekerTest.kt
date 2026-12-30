/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.ui.common

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import net.newpipe.newplayer.data.Chapter
import net.newpipe.newplayer.uiModel.InternalNewPlayerViewModel
import net.newpipe.newplayer.uiModel.uiState.MediaDetailsUiState
import net.newpipe.newplayer.uiModel.uiState.NewPlayerUIState
import net.newpipe.newplayer.uiModel.uiState.PlaybackProgressUiState
import net.newpipe.newplayer.uiModel.uiState.SeekingUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NewPlayerSeekerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val mockViewModel = mockk<InternalNewPlayerViewModel>(relaxed = true)
    private val newPlayerSeekerTag = "newPlayerSeeker"

    // region: State
    @Test
    fun `NewPlayerSeeker shows seekerPosition from the UI state`() {
        val uiState = NewPlayerUIState.DEFAULT.copy(seeking = SeekingUiState(seekerPosition = 0.3f))

        composeRule.setContent {
            NewPlayerSeeker(
                modifier = Modifier.testTag(newPlayerSeekerTag).width(300.dp),
                viewModel = mockViewModel,
                uiState = uiState,
            )
        }

        composeRule
            .onNodeWithTag(newPlayerSeekerTag)
            .assertRangeInfoEquals(ProgressBarRangeInfo(0.3f, 0f..1f))
    }

    @Test
    fun `NewPlayerSeeker updates when seekerPosition changes`() {
        val uiState = MutableStateFlow(NewPlayerUIState.DEFAULT.copy(seeking = SeekingUiState(seekerPosition = 0.3f)))

        composeRule.setContent {
            val state by uiState.collectAsState()

            NewPlayerSeeker(
                modifier = Modifier.testTag(newPlayerSeekerTag).width(300.dp),
                viewModel = mockViewModel,
                uiState = state,
            )
        }

        uiState.value = uiState.value.copy(seeking = SeekingUiState(seekerPosition = 0.6f))

        composeRule
            .onNodeWithTag(newPlayerSeekerTag)
            .assertRangeInfoEquals(ProgressBarRangeInfo(0.6f, 0f..1f))
    }
    // endregion

    // region: Tap
    @Test
    fun `NewPlayerSeeker tap calls seekPositionChanged`() {
        composeRule.setContent {
            NewPlayerSeeker(
                modifier = Modifier.testTag(newPlayerSeekerTag).width(300.dp),
                viewModel = mockViewModel,
                uiState = NewPlayerUIState.DEFAULT,
            )
        }

        composeRule
            .onNodeWithTag(newPlayerSeekerTag)
            .performTouchInput { click(center) }

        val position = slot<Float>()
        verify { mockViewModel.seekPositionChanged(capture(position)) }

        assertEquals(0.5f, position.captured)
    }

    @Test
    fun `NewPlayerSeeker tap calls seekingFinished once`() {
        composeRule.setContent {
            NewPlayerSeeker(
                modifier = Modifier.testTag(newPlayerSeekerTag).width(300.dp),
                viewModel = mockViewModel,
                uiState = NewPlayerUIState.DEFAULT,
            )
        }

        composeRule
            .onNodeWithTag(newPlayerSeekerTag)
            .performTouchInput { click(center) }

        verify(exactly = 1) { mockViewModel.seekingFinished() }
    }
    // endregion

    // region: Chapters
    @Test
    fun `NewPlayerSeeker with a chapter after the end of the video does not crash`() {
        // A 90 s chapter in a 60 s video.
        val chapters =
            listOf(
                Chapter(chapterStartInMs = 90_000, chapterTitle = "Outro", thumbnail = null),
            )
        val uiState =
            NewPlayerUIState.DEFAULT.copy(
                progress = PlaybackProgressUiState(durationInMs = 60_000),
                mediaDetails = MediaDetailsUiState(chapters = chapters),
            )

        composeRule.setContent {
            NewPlayerSeeker(
                modifier = Modifier.testTag(newPlayerSeekerTag).width(300.dp),
                viewModel = mockViewModel,
                uiState = uiState,
            )
        }

        composeRule.onNodeWithTag(newPlayerSeekerTag).assertExists()
    }

    @Test
    fun `NewPlayerSeeker with a chapter and an unknown duration does not crash`() {
        val chapters =
            listOf(
                Chapter(chapterStartInMs = 30_000, chapterTitle = "Inside", thumbnail = null),
            )
        val uiState =
            NewPlayerUIState.DEFAULT.copy(
                progress = PlaybackProgressUiState(durationInMs = C.TIME_UNSET),
                mediaDetails = MediaDetailsUiState(chapters = chapters),
            )

        composeRule.setContent {
            NewPlayerSeeker(
                modifier = Modifier.testTag(newPlayerSeekerTag).width(300.dp),
                viewModel = mockViewModel,
                uiState = uiState,
            )
        }

        composeRule.onNodeWithTag(newPlayerSeekerTag).assertExists()
    }
    // endregion
}
