package net.newpipe.newplayer.exoplayer

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MediaSource

/**
 * Interface to build a custom ExoPlayer instance. E.g. supply your own [MediaSource.Factory] via
 * [ExoPlayer.Builder.setMediaSourceFactory] inside the [create], for example to merge the streams
 * of an item, or to use a custom `HttpDataSource.Factory`.
 */
interface ExoPlayerFactory {
    fun create(context: Context): ExoPlayer
}
