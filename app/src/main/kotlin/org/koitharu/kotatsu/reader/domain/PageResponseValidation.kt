package org.koitharu.kotatsu.reader.domain

import java.io.IOException

internal object PageResponseValidation {
	fun requireImageCandidate(type: String?, subtype: String?) {
		if (type.equals("text", true) || subtype.equals("html", true) ||
			subtype.equals("json", true) || subtype?.endsWith("+json", true) == true ||
			subtype.equals("xhtml+xml", true)) {
			throw IOException("Expected image data, received a non-image response")
		}
	}
}
