package org.koitharu.kotatsu.core.util

import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.sync.Mutex
import kotlin.collections.HashMap
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

open class MultiMutex<T : Any> {

	// Every holder and waiter owns a reference. Never detach a mutex while another
	// coroutine is waiting for it, even during a cancellation or a handoff.
	private class Entry(val mutex: Mutex = Mutex(), var references: Int = 0)
	private val delegates = HashMap<T, Entry>()

	@VisibleForTesting
	val size: Int
		get() = synchronized(delegates) { delegates.size }

	fun isNotEmpty() = size != 0

	fun isEmpty() = size == 0

	suspend fun lock(element: T) {
		val entry = synchronized(delegates) {
			delegates.getOrPut(element) { Entry() }.also { it.references++ }
		}
		try {
			entry.mutex.lock()
		} catch (e: Throwable) {
			release(element, entry)
			throw e
		}
	}

	fun unlock(element: T) {
		val entry = synchronized(delegates) { delegates[element] } ?: return
		entry.mutex.unlock()
		release(element, entry)
	}

	private fun release(element: T, entry: Entry) {
		synchronized(delegates) {
			if (--entry.references == 0) delegates.remove(element)
		}
	}

	suspend inline fun <R> withLock(element: T, block: () -> R): R {
		contract {
			callsInPlace(block, InvocationKind.EXACTLY_ONCE)
		}
		lock(element)
		return try {
			block()
		} finally {
			unlock(element)
		}
	}
}
