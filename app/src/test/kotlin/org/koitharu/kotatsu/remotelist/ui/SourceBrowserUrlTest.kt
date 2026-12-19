package org.koitharu.kotatsu.remotelist.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceBrowserUrlTest {
	@Test fun configuredMirrorIsUsed() {
		assertEquals("https://example.org/", sourceHomeUrl("example.org"))
		assertEquals("https://mirror.example.org/", sourceHomeUrl("mirror.example.org"))
	}

	@Test fun explicitPortAndWhitespace() {
		assertEquals("https://example.org:8443/", sourceHomeUrl(" example.org:8443 "))
	}

	@Test fun unavailableDomainIsRejected() {
		assertNull(sourceHomeUrl(null))
		assertNull(sourceHomeUrl(""))
	}

	@Test fun malformedDomainIsRejected() {
		assertNull(sourceHomeUrl("https://example.org"))
		assertNull(sourceHomeUrl("example.org/path"))
		assertNull(sourceHomeUrl("example.org@other.example"))
		assertNull(sourceHomeUrl("example.org:99999"))
	}
}
