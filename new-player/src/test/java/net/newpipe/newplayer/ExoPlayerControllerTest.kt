package net.newpipe.newplayer

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import net.newpipe.newplayer.exoplayer.ExoPlayerController
import net.newpipe.newplayer.exoplayer.ExoPlayerFactory
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ExoPlayerControllerTest {
    @Test
    fun createExoPlayerUsesProvidedFactoryAndRegistersListener() {
        val player = mockk<ExoPlayer>(relaxed = true)
        val access = ExoPlayerController(mockk<Context>(), object : ExoPlayerFactory {
            override fun create(context: Context) = player
        })

        access.createExoPlayer()
        assertSame(player, access.currentPlayer.value)
        verify(exactly = 1) { player.addListener(any<Player.Listener>()) }
    }

    @Test
    fun createExoPlayerReleasesPreviousPlayerAndUsesProvidedFactory() {
        val first = mockk<ExoPlayer>(relaxed = true)
        val second = mockk<ExoPlayer>(relaxed = true)
        val players = listOf(first, second).iterator()
        val access = ExoPlayerController(mockk<Context>(), object : ExoPlayerFactory {
            override fun create(context: Context) = players.next()
        })

        access.createExoPlayer()
        assertSame(first, access.currentPlayer.value)
        access.createExoPlayer()

        assertSame(second, access.currentPlayer.value)
        verify(exactly = 1) { first.release() }
        verify(exactly = 1) { second.addListener(any<Player.Listener>()) }
    }

    @Test
    fun releaseClearsCurrentPlayerBeforeReleasingItAndIsIdempotent() {
        val player = mockk<ExoPlayer>(relaxed = true)
        val access = ExoPlayerController(mockk<Context>(), object : ExoPlayerFactory {
            override fun create(context: Context) = player
        })
        every { player.release() } answers {
            assertNull(access.currentPlayer.value)
        }

        access.createExoPlayer()
        assertSame(player, access.currentPlayer.value)

        access.release()
        assertNull(access.currentPlayer.value)
        access.release()

        verify(exactly = 1) { player.release() }
    }
}
