package org.koitharu.kotatsu.core.cache

import java.security.MessageDigest

internal object CoverIndexScope {

    fun create(
        source: String,
        version: String,
        revision: String,
        configuration: List<String>,
    ): String {
        require(source.isNotBlank())
        require(version.isNotBlank())
        require(revision.isNotBlank())

        val fields = listOf(
            "cover-scope-v3",
            source,
            version,
            revision,
        ) + configuration.sorted()

        val canonical = fields.joinToString("") {
            "${it.length}:$it"
        }

        return MessageDigest
            .getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
            .joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }
    }
}