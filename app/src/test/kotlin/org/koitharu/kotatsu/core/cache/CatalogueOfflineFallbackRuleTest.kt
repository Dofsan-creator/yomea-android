package org.koitharu.kotatsu.core.cache

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class CatalogueOfflineFallbackRuleTest {

	private val offline = { true }
	private val online = { false }

	@Test
	fun unknownHostAlwaysAllowsTheSavedCatalogue() {
		assertTrue(isNetworkUnreachable(UnknownHostException("x"), online))
	}

	@Test
	fun timeoutsAndRefusedConnectionsCountOnlyWithoutValidatedNetwork() {
		assertTrue(isNetworkUnreachable(SocketTimeoutException("t"), offline))
		assertTrue(isNetworkUnreachable(ConnectException("c"), offline))
		assertFalse(isNetworkUnreachable(SocketTimeoutException("t"), online))
		assertFalse(isNetworkUnreachable(ConnectException("c"), online))
	}

	@Test
	fun tlsAndOtherErrorsNeverHideBehindTheCache() {
		assertFalse(isNetworkUnreachable(SSLHandshakeException("tls"), offline))
		assertFalse(isNetworkUnreachable(IOException("HTTP 504"), offline))
	}
}
