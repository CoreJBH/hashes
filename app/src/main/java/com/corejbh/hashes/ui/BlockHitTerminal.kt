package com.corejbh.hashes.ui

import com.corejbh.hashes.session.BlockHitRecord
import com.corejbh.hashes.util.Format

/**
 * The body of the `BLOCK HIT` panel, as fixed-width terminal fields.
 *
 * The panel is a terminal, not a celebration: no emoji, no gradient, no brag. A
 * label column of one width, a value column after it, and the facts a block is
 * worth: the height it will be, the nonce that found it, what its hash is worth,
 * the whole hash, the subsidy the height pays to the payout address, and the
 * pool's verdict. Kept out of the composable so the alignment and the contents
 * are unit-tested without a screen.
 */
object BlockHitTerminal {

    const val HEADER = "// SOLO BLOCK CONFIRMED"

    /** The label column, wide enough for `HEIGHT`/`REWARD`/`STATUS` plus a gap. */
    const val LABEL_WIDTH = 7

    /** The hash is drawn over two rows of this many hex digits. */
    const val HASH_ROW = 32

    data class Field(
        val label: String,
        val value: String,
        /** The second half of the hash, whose label column stays blank. */
        val continuation: Boolean = false,
    )

    fun fields(record: BlockHitRecord): List<Field> {
        val hash = record.hashHex
        val fields = mutableListOf(
            Field("HEIGHT", record.blockHeight?.let(Format::count) ?: BlockHitRecord.UNKNOWN),
            Field("NONCE", record.nonceHex),
            Field("DIFF", Format.difficulty(record.shareDifficulty)),
        )
        if (hash.length <= HASH_ROW) {
            fields += Field("HASH", hash)
        } else {
            fields += Field("HASH", hash.take(HASH_ROW))
            fields += Field("", hash.substring(HASH_ROW), continuation = true)
        }
        fields += Field("REWARD", reward(record))
        fields += Field("STATUS", "ACCEPTED BY POOL")
        return fields
    }

    /**
     * `3.125 BTC -> bc1q...8k2h`: the subsidy the block's own height carries, and
     * the address the pool puts in its coinbase. Neither is assumed - a height the
     * coinbase did not carry prints `--` instead of last epoch's reward.
     */
    private fun reward(record: BlockHitRecord): String {
        val subsidy = record.subsidyBtc ?: BlockHitRecord.UNKNOWN
        return "$subsidy BTC -> ${record.addressLabel}"
    }
}
