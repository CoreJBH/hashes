package com.corejbh.hashes.ui

import com.corejbh.hashes.crypto.Hex

/**
 * Feeds `LIVE_HASH_STREAM` from one engine frame.
 *
 * The two modes pour at different rates on purpose. COOL draws one line per
 * 30 fps frame, which is what the stream always did and what keeps a cool device
 * cool. TURBO draws up to [TURBO_LINES_PER_FRAME] of the engine's newest digests
 * per 60 fps frame, so about 150-180 hashes a second run down the panel instead
 * of 30 — five to six times the old rate, from the same real hashes.
 *
 * What is drawn is always a digest the engine computed for the current job. A
 * line identical to the one above it is never pushed twice, so a stopped or
 * stalled engine does not fill the panel with one repeated hash.
 */
class LiveHashStream(private val stream: HashStream = HashStream()) {

    /** The last digest drawn, as display-order hex; the line to never repeat. */
    private var lastPushed: String? = null

    fun lines(): List<HashStream.Sample> = stream.lines()

    fun clear() {
        stream.clear()
        lastPushed = null
    }

    /**
     * Adds this frame's lines. [currentHash] is the digest the header panel
     * shows, in internal byte order, and [recent] the engine's recent digests
     * (newest first, internal order); either may be absent.
     *
     * Returns how many lines were added. The newest digest ends up at the top of
     * the panel, because [HashStream] keeps the newest sample first.
     */
    fun frame(turbo: Boolean, currentHash: ByteArray?, recent: List<ByteArray>): Int {
        val candidates = if (turbo && recent.isNotEmpty()) recent else listOfNotNull(currentHash)
        val budget = if (turbo) TURBO_LINES_PER_FRAME else COOL_LINES_PER_FRAME
        val fresh = ArrayList<String>(budget)
        for (digest in candidates) {
            if (fresh.size >= budget) break
            val hex = displayHex(digest) ?: continue
            if (hex == lastPushed || fresh.lastOrNull() == hex) continue
            fresh += hex
        }
        if (fresh.isEmpty()) return 0
        /* Oldest first: each push puts its line on top, so the last one pushed
         * is the newest of the frame. */
        for (hex in fresh.asReversed()) stream.push(hex)
        lastPushed = fresh.first()
        return fresh.size
    }

    /** Display-order hex of a digest, or null when there is no hash to draw. */
    private fun displayHex(digest: ByteArray): String? {
        if (digest.size != DIGEST_SIZE || digest.all { it == 0.toByte() }) return null
        return Hex.encode(digest.reversedArray())
    }

    companion object {
        /** COOL: the one line a 30 fps frame has always carried. */
        const val COOL_LINES_PER_FRAME = 1

        /** TURBO: real digests per 60 fps frame, three at most. */
        const val TURBO_LINES_PER_FRAME = 3

        private const val DIGEST_SIZE = 32
    }
}
