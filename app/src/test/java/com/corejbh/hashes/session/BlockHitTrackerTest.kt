package com.corejbh.hashes.session

import com.corejbh.hashes.TestVectors
import com.corejbh.hashes.crypto.Hex
import com.corejbh.hashes.engine.FoundShare
import com.corejbh.hashes.engine.HashWork
import com.corejbh.hashes.network.MiningJob
import com.corejbh.hashes.network.Target
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block hit judgement: a share is only a block when its own hash beats the job's
 * network target, and it only becomes one when the pool accepts it.
 */
class BlockHitTrackerTest {

    private val address = TestVectors.ADDRESS_P2WPKH
    private val height = 978_024L
    private val foundAt = 1_764_400_000_000L

    private fun job(jobId: String = "bf", nbits: String = TestVectors.BLOCK_NBITS) = MiningJob(
        jobId = jobId,
        previousHash = TestVectors.BLOCK_PREV_HASH_NOTIFY,
        coinbase1 = TestVectors.BLOCK_COINB1,
        coinbase2 = TestVectors.BLOCK_COINB2,
        merkleBranches = listOf(TestVectors.BLOCK_BRANCH_0, TestVectors.BLOCK_BRANCH_1),
        version = TestVectors.BLOCK_VERSION,
        networkBits = nbits,
        networkTime = TestVectors.BLOCK_NTIME,
        cleanJobs = true,
    )

    private fun work(job: MiningJob) = HashWork(
        jobId = job.jobId,
        headerPrefix = ByteArray(76),
        target = Target.toBytes(Target.fromDifficulty(1.0)),
        networkTime = job.networkTime,
        extranonce2 = "00000001",
        difficulty = 1.0,
    )

    /** A digest at the network target itself: the bar is "at or below", so this meets it. */
    private fun blockDigest(nbits: String = TestVectors.BLOCK_NBITS): ByteArray =
        Target.toBytes(Target.fromCompact(nbits)).reversedArray()

    /** One above the network target: the share is ordinary. */
    private fun ordinaryDigest(nbits: String = TestVectors.BLOCK_NBITS): ByteArray =
        Target.toBytes(Target.fromCompact(nbits).add(BigInteger.ONE)).reversedArray()

    private fun found(job: MiningJob, hash: ByteArray, nonce: Long = TestVectors.BLOCK_NONCE) =
        FoundShare(work = work(job), nonce = nonce, hash = hash)

    @Test
    fun `a share that meets the network target is confirmed into a record`() {
        val job = job()
        val tracker = BlockHitTracker()

        val candidate = tracker.consider(found(job, blockDigest()), job, height)
        assertEquals(1, tracker.pendingCount())
        assertEquals(job.jobId, candidate?.jobId)
        assertEquals(TestVectors.BLOCK_NONCE, candidate!!.nonce)
        assertEquals(height, candidate.blockHeight)

        val record = tracker.confirm(job.jobId, TestVectors.BLOCK_NONCE, address, foundAt)
        assertEquals(0, tracker.pendingCount())
        assertEquals(height, record?.blockHeight)
        assertEquals(address, record?.payoutAddress)
        assertEquals(foundAt, record?.foundAtMillis)
        assertEquals(TestVectors.BLOCK_NONCE, record?.nonce)
        assertEquals(Target.difficulty(TestVectors.BLOCK_NBITS), record?.networkDifficulty)
        /* The hash is at the target, so its own difficulty is the network's. */
        assertTrue(record!!.shareDifficulty > java.math.BigDecimal("14000"))
    }

    @Test
    fun `the record's hash is the digest in the order a block prints it`() {
        val job = job()
        val tracker = BlockHitTracker()
        val digest = blockDigest()

        tracker.consider(found(job, digest), job, height)
        val record = tracker.confirm(job.jobId, TestVectors.BLOCK_NONCE, address, foundAt)

        assertEquals(Hex.encode(digest.reversedArray()), record?.hashHex)
        /* A block hash prints with its zeros in front: 8 of them for this target. */
        assertTrue(record!!.hashHex.startsWith("00000000"))
        assertEquals(64, record.hashHex.length)
    }

    @Test
    fun `a share above the network target is not tracked at all`() {
        val job = job()
        val tracker = BlockHitTracker()

        assertNull(tracker.consider(found(job, ordinaryDigest()), job, height))
        assertEquals(0, tracker.pendingCount())
        assertNull(tracker.confirm(job.jobId, TestVectors.BLOCK_NONCE, address, foundAt))
    }

    @Test
    fun `a share the pool rejects is forgotten`() {
        val job = job()
        val tracker = BlockHitTracker()

        tracker.consider(found(job, blockDigest()), job, height)
        tracker.reject(job.jobId, TestVectors.BLOCK_NONCE)

        assertEquals(0, tracker.pendingCount())
        assertNull(tracker.confirm(job.jobId, TestVectors.BLOCK_NONCE, address, foundAt))
    }

    @Test
    fun `a reply for another job cannot confirm this job's candidate`() {
        val job = job(jobId = "bf")
        val tracker = BlockHitTracker()

        tracker.consider(found(job, blockDigest()), job, height)

        assertNull(tracker.confirm("c1", TestVectors.BLOCK_NONCE, address, foundAt))
        assertEquals(1, tracker.pendingCount())
    }

    @Test
    fun `a found share from a job the session has left is not judged`() {
        val old = job(jobId = "bf")
        val current = job(jobId = "c1")
        val tracker = BlockHitTracker()

        assertNull(tracker.consider(found(old, blockDigest()), current, height))
        assertEquals(0, tracker.pendingCount())
    }

    @Test
    fun `a candidate without the job to compare against is not judged`() {
        val tracker = BlockHitTracker()
        assertNull(tracker.consider(found(job(), blockDigest()), null, null))
        assertEquals(0, tracker.pendingCount())
    }

    @Test
    fun `the pending candidates are bounded`() {
        val job = job()
        val tracker = BlockHitTracker(maxPending = 2)

        tracker.consider(found(job, blockDigest(), nonce = 1), job, height)
        tracker.consider(found(job, blockDigest(), nonce = 2), job, height)
        tracker.consider(found(job, blockDigest(), nonce = 3), job, height)

        assertEquals(2, tracker.pendingCount())
        /* The oldest was dropped; a reply to it is a share, not a block. */
        assertNull(tracker.confirm(job.jobId, 1, address, foundAt))
        assertEquals(3L, tracker.confirm(job.jobId, 3, address, foundAt)?.nonce)
    }

    @Test
    fun `a new session starts with no candidates`() {
        val job = job()
        val tracker = BlockHitTracker()

        tracker.consider(found(job, blockDigest()), job, height)
        tracker.clear()

        assertEquals(0, tracker.pendingCount())
        assertNull(tracker.confirm(job.jobId, TestVectors.BLOCK_NONCE, address, foundAt))
    }

    @Test
    fun `the nonce prints as eight upper case hex digits`() {
        val record = BlockHitTracker()
            .let { tracker ->
                val job = job()
                tracker.consider(found(job, blockDigest(), nonce = 0x10572b0fL), job, height)
                tracker.confirm(job.jobId, 0x10572b0fL, address, foundAt)
            }
        assertEquals("0x10572B0F", record?.nonceHex)
    }

    @Test
    fun `the subsidy is the one this height's epoch pays`() {
        assertEquals("50", BlockSubsidy.btc(0))
        assertEquals("50", BlockSubsidy.btc(209_999))
        assertEquals("25", BlockSubsidy.btc(210_000))
        assertEquals("12.5", BlockSubsidy.btc(420_000))
        assertEquals("6.25", BlockSubsidy.btc(630_000))
        assertEquals("3.125", BlockSubsidy.btc(840_000))
        assertEquals("1.5625", BlockSubsidy.btc(1_050_000))
        assertEquals(5_000_000_000L, BlockSubsidy.satoshis(0))
        assertEquals(312_500_000L, BlockSubsidy.satoshis(978_024))
        assertNull(BlockSubsidy.btc(null))
    }

    @Test
    fun `an accepted block moves the tally and opens the panel`() {
        val record = BlockHitTracker()
            .let { tracker ->
                val job = job()
                tracker.consider(found(job, blockDigest()), job, height)
                tracker.confirm(job.jobId, TestVectors.BLOCK_NONCE, address, foundAt)
            }!!

        val state = MiningSessionState(accepted = 3, rejected = 1).withBlockHit(record)

        assertEquals(4, state.accepted)
        assertEquals(1, state.rejected)
        assertEquals(1, state.blocksFound)
        assertEquals(record, state.lastBlockHit)
        assertEquals(record, state.activeBlockHit)
        assertEquals("SOLO BLOCK ACCEPTED", state.status)
        assertTrue(state.notices.first().startsWith("SOLO BLOCK ACCEPTED #978,024"))
    }

    @Test
    fun `acknowledging closes the panel and keeps the count and the record`() {
        val record = BlockHitTracker()
            .let { tracker ->
                val job = job()
                tracker.consider(found(job, blockDigest()), job, height)
                tracker.confirm(job.jobId, TestVectors.BLOCK_NONCE, address, foundAt)
            }!!

        val acknowledged = MiningSessionState().withBlockHit(record).copy(activeBlockHit = null)

        assertNull(acknowledged.activeBlockHit)
        assertEquals(1, acknowledged.blocksFound)
        assertEquals(record, acknowledged.lastBlockHit)
    }

    @Test
    fun `an ordinary accepted share leaves the block tally alone`() {
        val state = MiningSessionState()

        assertEquals(0, state.blocksFound)
        assertNull(state.lastBlockHit)
        assertNull(state.activeBlockHit)
        assertFalse(state.status.startsWith("SOLO"))
    }
}
