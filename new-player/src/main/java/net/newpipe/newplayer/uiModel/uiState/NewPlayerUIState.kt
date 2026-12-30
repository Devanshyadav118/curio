/* NewPlayer
 *
 * @author Christian Schabesberger
 *
 * Copyright (C) NewPipe e.V. 2024 <code(at)newpipe-ev.de>
 *
 * NewPlayer is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NewPlayer is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NewPlayer.  If not, see <http://www.gnu.org/licenses/>.
 */

package net.newpipe.newplayer.uiModel.uiState

import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import net.newpipe.newplayer.data.Chapter
import net.newpipe.newplayer.ui.NewPlayerUI
import net.newpipe.newplayer.uiModel.NewPlayerViewModel
import net.newpipe.newplayer.uiModel.UIModeState

/**
 * Shows the state the UI is rendering. In the manner of MVVM, [NewPlayerViewModel] sends this
 * state over to [NewPlayerUI], to tell it what should be rendered.
 */
@UnstableApi
data class NewPlayerUIState(
    val presentation: PresentationUiState,
    val playback: PlaybackUiState,
    val video: VideoUiState,
    val seeking: SeekingUiState,
    val progress: PlaybackProgressUiState,
    val playlist: PlaylistUiState,
    val deviceControls: DeviceControlsUiState,
    val mediaDetails: MediaDetailsUiState,
    val playbackSettings: PlaybackSettingsUiState,
) {
    companion object {
        /**
         * Default object to initialize the UIState.
         */
        val DEFAULT =
            NewPlayerUIState(
                presentation = PresentationUiState(),
                playback = PlaybackUiState(),
                video = VideoUiState(),
                seeking = SeekingUiState(),
                progress = PlaybackProgressUiState(),
                playlist = PlaylistUiState(),
                deviceControls = DeviceControlsUiState(),
                mediaDetails = MediaDetailsUiState(),
                playbackSettings = PlaybackSettingsUiState(),
            )

        /**
         * Dummy object that is mainly used for Compose previews.
         */
        val DUMMY =
            DEFAULT.copy(
                presentation = PresentationUiState(uiMode = UIModeState.EMBEDDED_VIDEO),
                playback = PlaybackUiState(playing = true, playbackActive = true, isLoading = false),
                seeking =
                    SeekingUiState(
                        seekerPosition = 0.3f,
                        fastSeekSeconds = 10,
                    ),
                progress =
                    PlaybackProgressUiState(
                        playbackPositionInMs = 400,
                        durationInMs = 12000,
                        bufferedPercentage = 0.5f,
                    ),
                deviceControls = DeviceControlsUiState(soundVolume = 0.5f, brightness = 0.2f),
                mediaDetails =
                    MediaDetailsUiState(
                        linkAvailable = true,
                        timestampLinkAvailable = true,
                        currentlyAvailableTracks =
                            listOf(
                                dummyVideoFormat(1920, 1080),
                                dummyVideoFormat(1280, 720),
                                dummyVideoFormat(853, 480),
                                dummyAudioFormat("en"),
                                dummyAudioFormat("es"),
                            ),
                        currentlyPlayingTracks =
                            listOf(
                                dummyVideoFormat(1920, 1080),
                                dummyAudioFormat("es"),
                            ),
                        chapters =
                            arrayListOf(
                                Chapter(
                                    chapterStartInMs = 0,
                                    chapterTitle = "Intro",
                                    thumbnail = null,
                                ),
                                Chapter(
                                    chapterStartInMs = 5000,
                                    chapterTitle = "First Chapter",
                                    thumbnail = null,
                                ),
                                Chapter(
                                    chapterStartInMs = 10000,
                                    chapterTitle = "Second Chapter",
                                    thumbnail = null,
                                ),
                            ),
                    ),
                playlist =
                    PlaylistUiState(
                        playbackPositionInPlaylistMs = 5039,
                        shuffleEnabled = true,
                        currentlyPlaying =
                            MediaItem
                                .Builder()
                                .setUri(
                                    "https://ftp.fau.de/cdn.media.ccc.de/congress/2010/mp4-h264-HQ/27c3-4159-en-reverse_engineering_mos_6502.mp4",
                                ).setMediaId("0")
                                .setMediaMetadata(
                                    MediaMetadata
                                        .Builder()
                                        .setTitle("Superawesome Video")
                                        .setArtist("Yours truly")
                                        .setArtworkUri(null)
                                        .setDurationMs(4201000L)
                                        .build(),
                                ).build(),
                        currentPlaylistItemIndex = 1,
                        playList =
                            arrayListOf(
                                MediaItem
                                    .Builder()
                                    .setUri(
                                        "https://ftp.fau.de/cdn.media.ccc.de/congress/2010/mp4-h264-HQ/27c3-4159-en-reverse_engineering_mos_6502.mp4",
                                    ).setMediaId("0")
                                    .setMediaMetadata(
                                        MediaMetadata
                                            .Builder()
                                            .setTitle("Stream 1")
                                            .setArtist("Yours truly")
                                            .setArtworkUri(null)
                                            .setDurationMs(4201000L)
                                            .build(),
                                    ).build(),
                                MediaItem
                                    .Builder()
                                    .setUri(
                                        "https://ftp.fau.de/cdn.media.ccc.de/congress/2010/mp4-h264-HQ/27c3-4159-en-reverse_engineering_mos_6502.mp4",
                                    ).setMediaId("1")
                                    .setMediaMetadata(
                                        MediaMetadata
                                            .Builder()
                                            .setTitle("Stream 2")
                                            .setArtist("Yours truly")
                                            .setArtworkUri(null)
                                            .setDurationMs(3201000L)
                                            .build(),
                                    ).build(),
                                MediaItem
                                    .Builder()
                                    .setUri(
                                        "https://ftp.fau.de/cdn.media.ccc.de/congress/2010/mp4-h264-HQ/27c3-4159-en-reverse_engineering_mos_6502.mp4",
                                    ).setMediaId("2")
                                    .setMediaMetadata(
                                        MediaMetadata
                                            .Builder()
                                            .setTitle("Stream 3")
                                            .setArtist("Yours truly")
                                            .setArtworkUri(null)
                                            .setDurationMs(2201000L)
                                            .build(),
                                    ).build(),
                            ),
                    ),
                playbackSettings = PlaybackSettingsUiState(playbackParameters = PlaybackParameters(1.2f, 1.5f)),
            )
    }
}

@UnstableApi
private fun dummyVideoFormat(
    width: Int,
    height: Int,
) = Format
    .Builder()
    .setSampleMimeType(MimeTypes.VIDEO_H264)
    .setWidth(width)
    .setHeight(height)
    .setFrameRate(30F)
    .build()

@UnstableApi
private fun dummyAudioFormat(language: String) =
    Format
        .Builder()
        .setSampleMimeType(MimeTypes.AUDIO_AAC)
        .setAverageBitrate(49000)
        .setLanguage(language)
        .build()
