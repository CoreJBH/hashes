package com.corejbh.hashes.notification

import com.corejbh.hashes.TestVectors
import com.corejbh.hashes.session.BlockHitRecord
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shade's block card: the height in the title, the facts in the expansion. */
class BlockHitNotificationContentTest {

    private val hash = "3f1b7c2d4e5f60718293a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d"
        .take(48)
        .padStart(64, '0')

    private fun record(height: Long? = 978_024) = BlockHitRecord(
        blockHeight = height,
        hashHex = hash,
        nonce = 0x10572b0fL,
        shareDifficulty = BigDecimal("1.07e14"),
        networkDifficulty = BigDecimal("1.07e14"),
        payoutAddress = TestVectors.ADDRESS_P2WPKH,
        foundAtMillis = 1_764_400_000_000L,
    )

    @Test
    fun `the title carries the block height`() {
        assertEquals("SOLO BLOCK HIT // #978,024", BlockHitNotificationContent.of(record()).title)
    }

    @Test
    fun `the collapsed line carries the hash and the reward`() {
        val content = BlockHitNotificationContent.of(record())
        assertTrue(content.text, content.text.contains("3.125 BTC"))
        assertTrue(content.text, content.text.contains("..."))
        assertTrue(content.text, content.text.contains(hash.take(16)))
    }

    @Test
    fun `the expansion carries nonce, difficulty, payout address and the pool verdict`() {
        val big = BlockHitNotificationContent.of(record()).bigText
        assertTrue(big, big.contains("HASH    "))
        assertTrue(big, big.contains("NONCE   0x10572B0F"))
        assertTrue(big, big.contains("DIFF    1.07e14"))
        assertTrue(big, big.contains("REWARD  3.125 BTC -> "))
        assertTrue(big, big.contains(TestVectors.ADDRESS_P2WPKH.takeLast(8)))
        assertTrue(big, big.contains("STATUS  ACCEPTED BY POOL"))
    }

    @Test
    fun `an unknown height drops the number instead of inventing one`() {
        val content = BlockHitNotificationContent.of(record(height = null))
        assertEquals("SOLO BLOCK HIT //", content.title)
        assertTrue(content.bigText, content.bigText.contains("REWARD  -- BTC -> "))
        assertFalse(content.bigText, content.bigText.contains("3.125"))
        assertFalse(content.bigText, content.bigText.contains("null"))
    }

    @Test
    fun `the shade text is plain ascii apart from the separator`() {
        val content = BlockHitNotificationContent.of(record())
        val allowedPunctuation = setOf('\u00b7', ' ', ':', '/', '.', '+', ',', '-', '>', '#', '\n')
        val text = content.title + content.text + content.bigText
        for (character in text) {
            assertTrue(
                "unexpected character in the notification: $character",
                character.isLetterOrDigit() || character in allowedPunctuation,
            )
        }
    }
}
