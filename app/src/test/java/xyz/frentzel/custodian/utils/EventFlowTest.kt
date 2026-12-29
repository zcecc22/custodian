package xyz.frentzel.custodian.utils

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class EventFlowTest {

    @Test
    fun `a busy collector still sees every event`() = runBlocking {
        val events = EventFlow("wait")
        val seen = mutableListOf<String>()
        val collector = launch { events.flow.collect { seen += it } }
        yield()
        // No yield in between, as when the main thread is busy
        listOf("started", "started", "finished", "stopped").forEach(events::emit)
        yield()
        collector.cancel()
        assertEquals(listOf("wait", "started", "finished", "stopped"), seen)
    }

    @Test
    fun `a new collector sees only the last event`() = runBlocking {
        val events = EventFlow("wait")
        events.emit("finished")
        events.emit("stopped")
        assertEquals("stopped", events.flow.first())
    }
}
