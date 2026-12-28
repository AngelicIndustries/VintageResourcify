package industries.angelic.vintageresourcify.util

import java.util.concurrent.CompletableFuture

/** Evict by total bytes, sharing one pending request per key. No I/O under the lock. */
internal class ResponseCache(private val capacity: Int) {
    private val entries = LinkedHashMap<String, ByteArray>(16, 0.75f, true)
    private val pending = mutableMapOf<String, CompletableFuture<ByteArray?>>()
    private var bytes = 0

    @Synchronized
    fun get(key: String, fetch: () -> ByteArray?): CompletableFuture<ByteArray?> {
        entries[key]?.let { return CompletableFuture.completedFuture(it) }
        pending[key]?.let { return it }
        val request = CompletableFuture<ByteArray?>()
        pending[key] = request
        runAsync {
            val result = runCatching(fetch)
            synchronized(this) {
                if (pending[key] !== request) return@runAsync
                pending.remove(key)
                if (!request.isCancelled) result.getOrNull()?.let { store(key, it) }
            }
            result.fold(request::complete, request::completeExceptionally)
        }
        return request
    }

    private fun store(key: String, data: ByteArray) {
        if (data.isEmpty() || data.size > capacity) return
        val oldest = entries.entries.iterator()
        while (bytes > capacity - data.size) {
            bytes -= oldest.next().value.size
            oldest.remove()
        }
        entries[key] = data
        bytes += data.size
    }

    fun clear() {
        val requests = synchronized(this) {
            entries.clear()
            bytes = 0
            pending.values.toList().also { pending.clear() }
        }
        requests.forEach { it.cancel(false) }
    }
}
