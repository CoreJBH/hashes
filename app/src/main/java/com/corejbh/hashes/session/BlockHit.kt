package com.corejbh.hashes.session

import com.corejbh.hashes.crypto.Hex
import com.corejbh.hashes.engine.FoundShare
import com.corejbh.hashes.network.MiningJob
import com.corejbh.hashes.network.Target
import com.corejbh.hashes.util.Format
import java.math.BigDecimal
import java.util.Locale

/**
 * A share found against the pool's difficulty whose hash also beat the network
 * target - the one hash in the whole economy that a pool forwards as a block.
 *
 * It is only a candidate until the pool says so: a solo pool still answers a
 * share with `mining.submit` reply, and a hash can meet the network target of a
 * job the pool has already replaced. Nothing is announced on the strength of the
 * local comparison alone.
 */
data class BlockCandidate(
    val jobId: String,
    val nonce: Long,
    /** The hash in the order the terminal prints it: big-endian, leading zeros first. */
    val hashHex: String,
    /** Block height from the job's coinbase, when the pool puts BIP34 in it. */
    val blockHeight: Long?,
    /** Difficulty of the hash itself, the way a share's value is read. */
    val shareDifficulty: BigDecimal,
    /** Difficulty of the network target the hash had to beat. */
    val networkDifficulty: BigDecimal,
)

/**
 * A block this device found and the pool accepted. It lives in
 * [MiningSessionState] so the terminal, the notification and a later screen all
 * read the same record, and nothing about it is estimated: every field was
 * produced by the engine or read from the job the share came from.
 */
data class BlockHitRecord(
    val blockHeight: Long?,
    val hashHex: String,
    val nonce: Long,
    val shareDifficulty: BigDecimal,
    val networkDifficulty: BigDecimal,
    val payoutAddress: String,
    val foundAtMillis: Long,
) {
    /** The nonce as the terminal prints it: eight upper-case hex digits. */
    val nonceHex: String
        get() = "0x" + String.format(Locale.US, "%08X", nonce and 0xffffffffL)

    /** The height as a grouped count, or `--` when the coinbase carries none. */
    val heightLabel: String
        get() = blockHeight?.let(Format::count) ?: UNKNOWN

    /** The block subsidy at this height in BTC, computed from the halving schedule. */
    val subsidyBtc: String?
        get() = BlockSubsidy.btc(blockHeight)

    /** The payout address shortened for a fixed-width terminal row. */
    val addressLabel: String
        get() = if (payoutAddress.isEmpty()) UNKNOWN else Format.abbreviate(payoutAddress, 8, 8)

    companion object {
        const val UNKNOWN = "--"
    }
}

/**
 * Bitcoin's block subsidy: 50 BTC, halved every 210,000 blocks.
 *
 * The reward line of the block hit panel is the subsidy this block's height
 * actually carries, not a constant: the app does not print a number it cannot
 * derive, and a block found in the next epoch does not pay what the last one did.
 */
object BlockSubsidy {

    const val HALVING_INTERVAL = 210_000L

    private const val INITIAL_SATOSHIS = 5_000_000_000L

    /** The subsidy in satoshis at [height]; satoshis, so the result is exact. */
    fun satoshis(height: Long): Long {
        if (height < 0) return 0
        val halvings = height / HALVING_INTERVAL
        if (halvings >= 64) return 0
        return INITIAL_SATOSHIS shr halvings.toInt()
    }

    /** The subsidy in BTC, or null when the height is unknown. */
    fun btc(height: Long?): String? {
        val known = height ?: return null
        return BigDecimal.valueOf(satoshis(known)).movePointLeft(8).stripTrailingZeros().toPlainString()
    }
}

/**
 * Keeps the shares that beat the network target until the pool answers them.
 *
 * The engine hands over every hash that meets the bar the pool set, which on a
 * solo pool at difficulty one is a handful an hour; a block is the far rarer
 * event of one of those also landing under the network target. This class does
 * the second comparison and remembers the candidate by `(jobId, nonce)`, which is
 * what a `mining.submit` reply carries back - the hash itself never travels on
 * the wire, so the reply cannot be matched up any other way.
 *
 * A candidate is dropped when the pool rejects the share, and the pending set is
 * bounded: a pool that answers nothing must not let a session grow it without
 * end. A new session clears it.
 */
class BlockHitTracker(private val maxPending: Int = DEFAULT_MAX_PENDING) {

    private val lock = Any()

    private val pending = LinkedHashMap<Key, BlockCandidate>()

    private data class Key(val jobId: String, val nonce: Long)

    /**
     * Judges one found share against the network target, and remembers it when
     * it clears it. Returns the candidate, or null when this share is an ordinary
     * one.
     *
     * [job] is the job the session is hashing; a share whose work belongs to
     * another job is not judged at all, because its own job's target is not in
     * hand any more and a guess is worse than silence.
     */
    fun consider(found: FoundShare, job: MiningJob?, blockHeight: Long?): BlockCandidate? {
        if (job == null || job.jobId != found.work.jobId) return null
        if (found.hash.size != HASH_SIZE) return null
        val networkTarget = Target.fromCompact(job.networkBits)
        if (!Target.meetsTarget(found.hash, networkTarget)) return null
        val candidate = BlockCandidate(
            jobId = job.jobId,
            nonce = found.nonce,
            hashHex = Hex.encode(found.hash.reversedArray()),
            blockHeight = blockHeight,
            shareDifficulty = Target.hashDifficulty(found.hash),
            networkDifficulty = Target.difficulty(job.networkBits),
        )
        synchronized(lock) {
            pending[Key(candidate.jobId, candidate.nonce)] = candidate
            while (pending.size > maxPending) {
                val oldest = pending.keys.firstOrNull() ?: break
                pending.remove(oldest)
            }
        }
        return candidate
    }

    /**
     * The pool accepted the share: the candidate becomes a block. Null when this
     * share was an ordinary one, which is the case that must stay quiet.
     */
    fun confirm(jobId: String, nonce: Long, payoutAddress: String, nowMillis: Long): BlockHitRecord? {
        val candidate = synchronized(lock) { pending.remove(Key(jobId, nonce)) } ?: return null
        return BlockHitRecord(
            blockHeight = candidate.blockHeight,
            hashHex = candidate.hashHex,
            nonce = candidate.nonce,
            shareDifficulty = candidate.shareDifficulty,
            networkDifficulty = candidate.networkDifficulty,
            payoutAddress = payoutAddress,
            foundAtMillis = nowMillis,
        )
    }

    /** The pool rejected the share: the candidate will never be a block. */
    fun reject(jobId: String, nonce: Long) {
        synchronized(lock) { pending.remove(Key(jobId, nonce)) }
    }

    /** A new session starts with no candidates from the last one. */
    fun clear() {
        synchronized(lock) { pending.clear() }
    }

    /** How many candidates wait for a reply; the tests read it. */
    fun pendingCount(): Int = synchronized(lock) { pending.size }

    companion object {
        /** Shares held for a pool reply; a solo pool answers a share in seconds. */
        const val DEFAULT_MAX_PENDING = 16

        private const val HASH_SIZE = 32
    }
}

/**
 * The state of a block the pool accepted: the tally, the record, the modal the
 * terminal shows, and the line the event log keeps.
 *
 * `accepted` moves with it because the pool's accept is what made this a share;
 * the modal is [activeBlockHit] and closing it clears only that field, so the
 * count and the last record survive the acknowledgement.
 */
internal fun MiningSessionState.withBlockHit(record: BlockHitRecord): MiningSessionState = copy(
    accepted = accepted + 1,
    blocksFound = blocksFound + 1,
    lastBlockHit = record,
    activeBlockHit = record,
    status = "SOLO BLOCK ACCEPTED",
    notices = (listOf(blockHitNotice(record)) + notices).take(MiningSession.MAX_NOTICES),
)

/** The log line of a block: the height first, then the hash it was found with. */
internal fun blockHitNotice(record: BlockHitRecord): String =
    "SOLO BLOCK ACCEPTED #" + record.heightLabel + " " + Format.abbreviate(record.hashHex, 8, 8)
