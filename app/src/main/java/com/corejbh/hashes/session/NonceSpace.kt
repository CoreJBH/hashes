package com.corejbh.hashes.session

import com.corejbh.hashes.engine.EngineSnapshot

/** How much of the running header's 32-bit nonce space the engine has walked. */
internal object NonceSpace {

    private const val SIZE = 1L shl 32

    /**
     * True when the header is used up, or will be within [withinMillis] at the
     * rate the engine reports. The engine counts hashes from zero for each
     * header it is handed, and a job starts at nonce 0.
     */
    fun isNearlySpent(snapshot: EngineSnapshot, withinMillis: Long): Boolean {
        val soon = (snapshot.hashRate.coerceAtLeast(0.0) * withinMillis / 1000.0).toLong()
        return snapshot.hashesTried + soon >= SIZE
    }
}
