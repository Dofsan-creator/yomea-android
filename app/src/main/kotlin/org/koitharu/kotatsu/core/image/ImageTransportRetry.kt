package org.koitharu.kotatsu.core.image

import java.io.EOFException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Bounded retry for a transport interruption, not for a server refusal. */
internal object ImageTransportRetry {
	const val DELAY_MS = 1000L
	fun shouldRetry(error: Throwable, retries: Int): Boolean {
		if (retries >= 1) return false
		var cause: Throwable? = error
		repeat(8) {
			val current = cause ?: return false
			if (current is SocketTimeoutException || current is SocketException ||
				current is UnknownHostException || current is EOFException) return true
			cause = current.cause?.takeUnless { it === current }
		}
		return false
	}
}
