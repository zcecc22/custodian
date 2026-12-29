package xyz.frentzel.custodian.utils

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The last event for a new collector, as in a StateFlow, but every event for one that is already
 * collecting. A StateFlow drops what a busy collector has not seen yet: when "finished" and
 * "stopped" follow each other, "finished" could get lost.
 */
class EventFlow<T>(initial: T) {

    private val events = MutableSharedFlow<T>(
        replay = 1,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    ).apply { tryEmit(initial) }

    val flow: Flow<T> = events.distinctUntilChanged()

    fun emit(event: T) {
        // Never fails: the oldest event goes when the buffer is full
        events.tryEmit(event)
    }
}
