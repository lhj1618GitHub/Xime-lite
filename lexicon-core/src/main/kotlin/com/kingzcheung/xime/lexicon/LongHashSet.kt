package com.kingzcheung.xime.lexicon

/**
 * 只存 64 位指纹的开放寻址哈希集合。
 *
 * 大词库去重时若用 `HashSet<String>`，每个键是一整条「词+码」字符串，
 * 上百万条就要上百 MB 堆，是最容易 OOM 的一环。这里只存 64 位哈希，
 * 数组连续分配、没有对象开销。
 *
 * 指纹碰撞的概率在百万级条目下约为 1e-8，真撞上只会多丢一条同码词条。
 */
internal class LongHashSet(estimatedSize: Int = 1024) {

    private var slots: LongArray = LongArray(capacityFor(estimatedSize))
    private var used = 0

    val size: Int get() = used

    /** @return true 表示新元素；false 表示已存在（或指纹撞上了已有元素）。 */
    fun add(value: Long): Boolean {
        val key = if (value == EMPTY) 1L else value
        if (used * 10L >= slots.size.toLong() * 6L) grow()
        if (!insert(slots, key)) return false
        used++
        return true
    }

    fun contains(value: Long): Boolean {
        val key = if (value == EMPTY) 1L else value
        var index = indexOf(key, slots.size)
        while (true) {
            val slot = slots[index]
            if (slot == EMPTY) return false
            if (slot == key) return true
            index = (index + 1) and (slots.size - 1)
        }
    }

    private fun insert(target: LongArray, key: Long): Boolean {
        var index = indexOf(key, target.size)
        while (true) {
            val slot = target[index]
            if (slot == EMPTY) {
                target[index] = key
                return true
            }
            if (slot == key) return false
            index = (index + 1) and (target.size - 1)
        }
    }

    private fun grow() {
        val grown = LongArray(slots.size shl 1)
        for (slot in slots) {
            if (slot != EMPTY) insert(grown, slot)
        }
        slots = grown
    }

    private fun indexOf(key: Long, capacity: Int): Int =
        (spread(key).toInt()) and (capacity - 1)

    /** murmur3 的 finalizer：去掉低位聚集，顺序增长的值也能均匀落位。 */
    private fun spread(value: Long): Long {
        var h = value
        h = h xor (h ushr 33)
        h *= -49064778989728563L
        h = h xor (h ushr 33)
        h *= -4265267296055464877L
        h = h xor (h ushr 33)
        return h
    }

    private companion object {
        const val EMPTY = 0L

        fun capacityFor(estimatedSize: Int): Int {
            val target = maxOf(estimatedSize.toLong() * 2L, 16L)
            var capacity = 16
            while (capacity.toLong() < target && capacity < (1 shl 30)) capacity = capacity shl 1
            return capacity
        }
    }
}
