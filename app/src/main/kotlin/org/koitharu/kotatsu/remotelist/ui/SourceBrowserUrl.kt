package org.koitharu.kotatsu.remotelist.ui

import org.koitharu.kotatsu.settings.utils.validation.DomainValidator

/** Open the current configured host, independently of catalogue loading. */
internal fun sourceHomeUrl(configuredDomain: String?): String? {
	val domain = configuredDomain?.trim() ?: return null
	if (!DomainValidator.isValidDomain(domain)) return null
	return "https://$domain/"
}
