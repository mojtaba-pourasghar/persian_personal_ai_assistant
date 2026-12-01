package ir.alita.core.audio

/**
 * Fixed-capacity circular PCM buffer. Keeps the most recent [capacity] samples so that audio
 * spoken just *before* a detection (pre-roll) is never lost. Not thread-safe by design: the
 * capture pipeline owns it on a single thread.
 */
class RingBuffer(val capacity: Int) {
    private val data = ShortArray(capacity)
    private var writePos = 0
    var size: Int = 0
        private set

    /** Total samples ever written; lets callers address absolute positions. */
    var totalWritten: Long = 0
        private set

    fun write(samples: ShortArray, offset: Int = 0, length: Int = samples.size - offset) {
        var src = offset
        var remaining = length
        if (remaining >= capacity) {
            src += remaining - capacity
            remaining = capacity
        }
        while (remaining > 0) {
            val chunk = minOf(remaining, capacity - writePos)
            System.arraycopy(samples, src, data, writePos, chunk)
            writePos = (writePos + chunk) % capacity
            src += chunk
            remaining -= chunk
        }
        size = minOf(capacity, size + length)
        totalWritten += length
    }

    /** Returns the last [count] samples (or fewer if not available), oldest first. */
    fun readLast(count: Int): ShortArray {
        val n = minOf(count, size)
        val out = ShortArray(n)
        val start = (writePos - n + capacity) % capacity
        val first = minOf(n, capacity - start)
        System.arraycopy(data, start, out, 0, first)
        if (first < n) System.arraycopy(data, 0, out, first, n - first)
        return out
    }

    fun clear() {
        writePos = 0
        size = 0
    }
}
