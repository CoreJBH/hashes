package com.corejbh.hashes.notification

import com.corejbh.hashes.session.BlockHitRecord
import com.corejbh.hashes.util.Format

/**
 * What the shade says when a block found on this device is accepted by the pool.
 *
 * It is the one notification this app raises with a sound: the card carries the
 * height in the title, the hash and the reward on the collapsed line, and the
 * facts a block is worth reading - nonce, difficulty, reward to the payout
 * address, the pool's verdict - when it is expanded. Kept apart from the service
 * so the wording is unit-tested without Android.
 */
data class BlockHitNotificationContent(
    val title: String,
    val text: String,
    val bigText: String,
) {
    companion object {

        fun of(record: BlockHitRecord): BlockHitNotificationContent {
            val height = if (record.blockHeight != null) " #" + record.heightLabel else ""
            val reward = record.subsidyBtc?.let { "$it BTC" } ?: (BlockHitRecord.UNKNOWN + " BTC")
            val hash = Format.abbreviate(record.hashHex, 16, 8)
            return BlockHitNotificationContent(
                title = "SOLO BLOCK HIT //$height",
                text = "$hash \u00b7 $reward",
                bigText = buildString {
                    append("HASH    ").append(hash)
                    append('\n').append("NONCE   ").append(record.nonceHex)
                    append('\n').append("DIFF    ").append(Format.difficulty(record.shareDifficulty))
                    append('\n').append("REWARD  ").append(reward).append(" -> ").append(record.addressLabel)
                    append('\n').append("STATUS  ACCEPTED BY POOL")
                },
            )
        }
    }
}
