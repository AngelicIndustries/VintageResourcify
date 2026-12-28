package industries.angelic.vintageresourcify.util

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ResponseCacheTest {
    @Test fun evictsByBytesInAccessOrderAndSkipsFailuresAndOversizedEntries() {
        val cache = ResponseCache(6)
        fun get(key: String, value: String?) = cache.get(key) { value?.toByteArray() }.get()?.decodeToString()
        assertEquals("abc", get("A", "abc"))
        assertEquals("def", get("B", "def"))
        assertEquals("abc", get("A", null))
        assertEquals("x", get("C", "x"))
        assertEquals("oversized", get("D", "oversized"))
        assertNull(get("D", null))
        assertEquals("abc", get("A", null))
        assertNull(get("B", null))
        assertEquals("ok", get("B", "ok"))
    }

    @Test(timeout = 10000) fun pendingFetchIsSharedAndClearingDoesNotPoisonNextRequest() {
        val cache = ResponseCache(1024)
        val release = CountDownLatch(1)
        val started = CountDownLatch(1)
        val first = cache.get("url") {
            started.countDown()
            release.await(5, TimeUnit.SECONDS)
            byteArrayOf(1)
        }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            repeat(1000) { assertSame(first, cache.get("url") { error("Duplicate fetch") }) }
            cache.clear()
            assertTrue(first.isCancelled)
            assertArrayEquals(byteArrayOf(2), cache.get("url") { byteArrayOf(2) }.get())
        } finally {
            release.countDown()
        }
        assertArrayEquals(byteArrayOf(2), cache.get("url") { error("Missing entry") }.get())
    }

    @Test(timeout = 15000) fun concurrentEvictionStress() {
        val cache = ResponseCache(512)
        repeat(50) { batch ->
            val requests = (0..99).map { id ->
                val key = (batch + id) % 60
                key to cache.get(key.toString()) { ByteArray(16 + key) { key.toByte() } }
            }
            requests.forEach { (key, future) ->
                assertArrayEquals(ByteArray(16 + key) { key.toByte() }, future.get())
            }
        }
    }
}
