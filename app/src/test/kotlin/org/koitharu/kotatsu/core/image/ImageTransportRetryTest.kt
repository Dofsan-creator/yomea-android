package org.koitharu.kotatsu.core.image

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class ImageTransportRetryTest {
	@Test fun transientErrorsRetryOnlyOnce() {
		assertTrue(ImageTransportRetry.shouldRetry(SocketTimeoutException(), 0))
		assertTrue(ImageTransportRetry.shouldRetry(IOException(UnknownHostException()), 0))
		assertFalse(ImageTransportRetry.shouldRetry(SocketTimeoutException(), 1))
		assertFalse(ImageTransportRetry.shouldRetry(SSLHandshakeException("certificate"), 0))
		assertFalse(ImageTransportRetry.shouldRetry(IOException("HTTP 403"), 0))
	}
}
