package com.corejbh.hashes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The live stream's rate rule: COOL one line per 30 fps frame, TURBO up to three
 * real digests per 60 fps frame, and never the same line twice in a row.
 */
class LiveHashStreamTest {

    /** A digest whose display-order hex starts with [marker], as the panel shows it. */
    private fun digestOf(marker: Int): ByteArray {
        val digest = ByteArray(32)
        digest[31] = (marker and 0xff).toByte()
        digest[30] = ((marker ushr 8) and 0xff).toByte()
        return digest
    }

    private fun topOf(live: LiveHashStream, count: Int): List<String> =
        live.lines().take(count).map { it.hex.take(4) }

    @Test
    fun `turbo draws the frame's digests newest first`() {
        val live = LiveHashStream()

        val added = live.frame(true, null, listOf(digestOf(3), digestOf(2), digestOf(1)))

        assertEquals(3, added)
        assertEquals(listOf("0300", "0200", "0100"), topOf(live, 3))
    }

    @Test
    fun `turbo stops at three digests even when the engine offers more`() {
        val live = LiveHashStream()

        val added = live.frame(true, null, (9 downTo 1).map { digestOf(it) })

        assertEquals(LiveHashStream.TURBO_LINES_PER_FRAME, added)
        assertEquals(listOf("0900", "0800", "0700"), topOf(live, 3))
    }

    @Test
    fun `a hash identical to the line above is not pushed again`() {
        val live = LiveHashStream()
        live.frame(true, null, listOf(digestOf(7)))

        assertEquals(0, live.frame(true, null, listOf(digestOf(7))))
        assertEquals(1, live.lines().size)

        /* The repeated digest does not crowd out the new one behind it. */
        assertEquals(1, live.frame(true, null, listOf(digestOf(7), digestOf(6))))
        assertEquals(listOf("0600", "0700"), topOf(live, 2))
    }

    @Test
    fun `cool draws one line per frame, whatever the engine offers`() {
        val live = LiveHashStream()

        val added = live.frame(false, digestOf(5), listOf(digestOf(4), digestOf(3), digestOf(2)))

        assertEquals(LiveHashStream.COOL_LINES_PER_FRAME, added)
        assertEquals(listOf("0500"), topOf(live, 1))
    }

    @Test
    fun `a second of turbo frames pours five to six times thirty lines`() {
        val live = LiveHashStream()
        var marker = 1
        var drawn = 0

        /* One second of frames at 60 fps, each with three digests the engine
         * computed since the last one. */
        repeat(FRAMES_PER_SECOND) {
            val frameHashes = (0 until LiveHashStream.TURBO_LINES_PER_FRAME).map { digestOf(marker++) }
            drawn += live.frame(true, null, frameHashes)
        }

        assertEquals(FRAMES_PER_SECOND * LiveHashStream.TURBO_LINES_PER_FRAME, drawn)
        assertTrue("turbo drew $drawn lines in a second", drawn >= 30 * 5)
        /* The whole second is still in the buffer, which holds several times the
         * lines a panel draws, so the panel is never short while TURBO pours. */
        assertEquals(drawn, live.lines().size)
        assertTrue(drawn > PANEL_LINES)
    }

    @Test
    fun `the slow mode still draws thirty lines a second`() {
        val live = LiveHashStream()
        var drawn = 0

        repeat(COOL_FRAMES_PER_SECOND) { frame ->
            drawn += live.frame(false, digestOf(frame + 1), emptyList())
        }

        assertEquals(COOL_FRAMES_PER_SECOND, drawn)
    }

    @Test
    fun `a turbo frame without a ring falls back to the single current hash`() {
        val live = LiveHashStream()

        assertEquals(1, live.frame(true, digestOf(9), emptyList()))
        assertEquals(0, live.frame(true, digestOf(9), emptyList()))
    }

    @Test
    fun `a zero digest is never drawn`() {
        val live = LiveHashStream()

        assertEquals(0, live.frame(false, ByteArray(32), emptyList()))
        assertEquals(0, live.frame(true, null, listOf(ByteArray(32))))
        assertTrue(live.lines().isEmpty())
    }

    @Test
    fun `clear empties the panel and forgets the last line`() {
        val live = LiveHashStream()
        live.frame(false, digestOf(1), emptyList())

        live.clear()

        assertTrue(live.lines().isEmpty())
        assertEquals(1, live.frame(false, digestOf(1), emptyList()))
    }

    private companion object {
        const val FRAMES_PER_SECOND = 60
        const val COOL_FRAMES_PER_SECOND = 30
        /** More lines than a tall phone's stream panel has rows. */
        const val PANEL_LINES = 24
    }
}
