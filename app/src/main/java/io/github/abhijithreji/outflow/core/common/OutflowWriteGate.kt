package io.github.abhijithreji.outflow.core.common

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serializes all financial mutations (UI repositories, reminder workers, backup export,
 * restore Replace All, and Clear All) so concurrent writers never interleave (PRD §6).
 */
@Singleton
class OutflowWriteGate @Inject constructor() {
    private val mutex = Mutex()

    suspend fun <T> withExclusiveAccess(block: suspend () -> T): T = mutex.withLock { block() }
}
