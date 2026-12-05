package com.haoze.diting.platform

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class NotificationStatsItemsCacheTest {
    @Test
    fun `identical inputs parse only once`() {
        var calls = 0
        val cache = NotificationStatsItemsCache { raw, _, _ ->
            calls++
            listOf(raw)
        }
        val first = cache.get("total", true, false)
        repeat(1000) { assertSame(first, cache.get("total", true, false)) }
        assertEquals(listOf("total"), first)
        assertEquals(1, calls)
    }

    @Test
    fun `all inputs are part of the key and returning to an old key reparses`() {
        val inputs = mutableListOf<Triple<String, Boolean, Boolean>>()
        val cache = NotificationStatsItemsCache { raw, hasRaw, speed ->
            inputs.add(Triple(raw, hasRaw, speed))
            if (hasRaw) raw.split(',').filter { it.isNotEmpty() }
            else if (speed) listOf("speed") else emptyList()
        }
        assertEquals(emptyList<String>(), cache.get("", false, false))
        assertEquals(listOf("speed"), cache.get("", false, true))
        assertEquals(emptyList<String>(), cache.get("", true, true))
        assertEquals(listOf("total"), cache.get("total", true, true))
        assertEquals(listOf("total"), cache.get("total", true, false))
        assertEquals(emptyList<String>(), cache.get("", false, false))
        assertEquals(6, inputs.size)
        assertEquals(inputs.first(), inputs.last())
    }

    @Test
    fun `failed parsing is not cached`() {
        var calls = 0
        val cache = NotificationStatsItemsCache { _, _, _ ->
            calls++
            if (calls == 1) throw IllegalStateException("unavailable")
            listOf("total")
        }
        try {
            cache.get("total", true, false)
            throw AssertionError("expected parser failure")
        } catch (_: IllegalStateException) {
            // Preserve the failure and retry the same input next time.
        }
        assertEquals(listOf("total"), cache.get("total", true, false))
        assertEquals(2, calls)
    }

    @Test
    fun `cached output cannot be modified by the parser or a reader`() {
        val source = mutableListOf("total")
        val cache = NotificationStatsItemsCache { _, _, _ -> source }
        val items = cache.get("total", true, false)
        assertNotSame(source, items)
        source.clear()
        assertEquals(listOf("total"), items)
        try {
            (items as MutableList<String>).clear()
            throw AssertionError("expected immutable output")
        } catch (_: UnsupportedOperationException) {
            // Other readers must continue seeing the original parse result.
        }
        assertSame(items, cache.get("total", true, false))
    }

    @Test
    fun `concurrent readers share one fully parsed result`() {
        val calls = AtomicInteger()
        val cache = NotificationStatsItemsCache { _, _, _ ->
            calls.incrementAndGet()
            listOf("total", "speed")
        }
        val pool = Executors.newFixedThreadPool(8)
        try {
            val tasks = List(100) { Callable { cache.get("total,speed", true, false) } }
            val results = pool.invokeAll(tasks).map { it.get(5, TimeUnit.SECONDS) }
            results.forEach { assertSame(results.first(), it) }
            assertEquals(listOf("total", "speed"), results.first())
            assertEquals(1, calls.get())
        } finally {
            pool.shutdownNow()
        }
    }
}
