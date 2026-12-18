package org.koitharu.kotatsu.core.exceptions

import okio.IOException

/** Only public HTTP requests for the exact configured source host may request consent. */
class SourceCleartextConsentException(
	val sourceName: String,
	val host: String,
) : IOException("Public HTTP access requires consent for $host")

class SourceCleartextBlockedException : IOException("This HTTP request is not permitted")

fun Throwable.findCleartextConsentException(): SourceCleartextConsentException? =
	generateSequence(this) { it.cause?.takeIf { cause -> cause !== it } }
		.filterIsInstance<SourceCleartextConsentException>()
		.firstOrNull()
