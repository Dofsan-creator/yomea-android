package org.koitharu.kotatsu.reader.domain

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class PageResponseValidationTest {
	@Test fun allowsImagesAndUnknownMime() {
		PageResponseValidation.requireImageCandidate("image", "webp")
		PageResponseValidation.requireImageCandidate("application", "octet-stream")
		PageResponseValidation.requireImageCandidate(null, null)
	}
	@Test fun rejectsErrorDocuments() {
		for ((type, subtype) in listOf("text" to "html", "application" to "json", "application" to "problem+json")) {
			assertTrue(runCatching { PageResponseValidation.requireImageCandidate(type, subtype) }.exceptionOrNull() is IOException)
		}
	}
}
