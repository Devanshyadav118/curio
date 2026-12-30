package net.newpipe.newplayer

/** @hide */
internal interface InternalNewPlayer : NewPlayer {
    fun registerPlaybackErrorCallback(handler: PlaybackErrorHandler)

    fun unregisterPlaybackErrorCallback(handler: PlaybackErrorHandler)
}