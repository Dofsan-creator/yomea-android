package org.koitharu.kotatsu.discover.data

/** Bounded access-order cache; evictions affect only reloadable catalogue data. */
internal class DiscoverMemoryCache<K, V>(private val capacity: Int) {
    init { require(capacity > 0) }
    private val entries = LinkedHashMap<K, V>(capacity, 0.75f, true)

    @Synchronized
    operator fun get(key: K): V? = entries[key]

    @Synchronized
    operator fun set(key: K, value: V) {
        entries[key] = value
        while (entries.size > capacity) {
            val iterator = entries.entries.iterator()
            iterator.next()
            iterator.remove()
        }
    }
}
