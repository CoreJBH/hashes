package com.corejbh.hashes.ui

import com.corejbh.hashes.TestVectors
import com.corejbh.hashes.session.BlockHitRecord
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The block hit panel's body: the rows, their alignment, and that nothing on it
 * is a number the app did not derive.
 */
class BlockHitTerminalTest {

    /** A block hash shape: leading zeros, then the digest's own digits. */
    private val hash = "3f1b7c2d4e5f60718293a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3c4d"
        .take(48)
        .padStart(64, '0')

    private fun record(
        height: Long? = 978_024,
        address: String = TestVectors.ADDRESS_P2WPKH,
    ) = BlockHitRecord(
        blockHeight = height,
        hashHex = hash,
        nonce = 0x10572b0fL,
        shareDifficulty = BigDecimal("1.07e14"),
        networkDifficulty = BigDecimal("1.07e14"),
        payoutAddress = address,
        foundAtMillis = 1_764_400_000_000L,
    )

    @Test
    fun `the panel lists height, nonce, difficulty, hash, reward and status`() {
        val labels = BlockHitTerminal.fields(record()).filter { !it.continuation }.map { it.label }
        assertEquals(listOf("HEIGHT", "NONCE", "DIFF", "HASH", "REWARD", "STATUS"), labels)
    }

    @Test
    fun `every label pads to the one label width`() {
        val fields = BlockHitTerminal.fields(record())
        for (field in fields) {
            assertTrue(
                "label '${field.label}' is wider than the column",
                field.label.length < BlockHitTerminal.LABEL_WIDTH,
            )
            assertEquals(
                "the padded label column is fixed width",
                BlockHitTerminal.LABEL_WIDTH,
                field.label.padEnd(BlockHitTerminal.LABEL_WIDTH).length,
            )
        }
    }

    @Test
    fun `the whole hash is drawn over two aligned rows`() {
        val fields = BlockHitTerminal.fields(record())
        val rows = fields.filter { it.label == "HASH" || it.continuation }

        assertEquals(2, rows.size)
        assertEquals(BlockHitTerminal.HASH_ROW, rows[0].value.length)
        assertEquals(BlockHitTerminal.HASH_ROW, rows[1].value.length)
        assertEquals(hash, rows.joinToString("") { it.value })
        /* The second row keeps the label column blank, so the two rows line up. */
        assertEquals("", rows[1].label)
    }

    @Test
    fun `the reward is this height's subsidy to the payout address`() {
        val reward = BlockHitTerminal.fields(record()).first { it.label == "REWARD" }.value
        assertTrue(reward, reward.startsWith("3.125 BTC -> "))
        assertTrue(reward, reward.endsWith(TestVectors.ADDRESS_P2WPKH.takeLast(8)))
        assertTrue(reward, reward.contains("..."))
    }

    @Test
    fun `an unknown height prints no invented reward or height`() {
        val fields = BlockHitTerminal.fields(record(height = null))
        assertEquals("--", fields.first { it.label == "HEIGHT" }.value)
        val reward = fields.first { it.label == "REWARD" }.value
        assertTrue(reward, reward.startsWith("-- BTC -> "))
        assertFalse(reward, reward.contains("3.125"))
    }

    @Test
    fun `the nonce and difficulty are the terminal's own notation`() {
        val fields = BlockHitTerminal.fields(record())
        assertEquals("0x10572B0F", fields.first { it.label == "NONCE" }.value)
        assertEquals("1.07e14", fields.first { it.label == "DIFF" }.value)
        assertEquals("978,024", fields.first { it.label == "HEIGHT" }.value)
    }

    @Test
    fun `the panel is plain ascii`() {
        val text = BlockHitTerminal.HEADER + BlockHitTerminal.fields(record()).joinToString("") {
            it.label + it.value
        }
        for (character in text) {
            assertTrue("unexpected character in the panel: $character", character.code in 32..126)
        }
    }
}
