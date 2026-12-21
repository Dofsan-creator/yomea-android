package org.koitharu.kotatsu.core.cache

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.koitharu.kotatsu.filter.data.MangaListFilterSerializer
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.security.MessageDigest

internal object CatalogueCacheKey {

    fun create(
        source: String,
        parserRevision: String,
        domain: String,
        configurationFingerprint: String,
        offset: Int,
        order: SortOrder,
        filter: MangaListFilter,
    ): String {
        require(source.isNotBlank())
        require(parserRevision.isNotBlank())
        require(domain.isNotBlank())
        require(configurationFingerprint.isNotBlank())
        require(offset >= 0)

        val serialized = Json.encodeToString(
            MangaListFilterSerializer,
            filter,
        )

        val canonical = normalize(
            Json.parseToJsonElement(serialized)
        ).toString()

        val fields = listOf(
            "catalogue-v3",
            source,
            parserRevision,
            domain,
            configurationFingerprint,
            offset.toString(),
            order.name,
            canonical,
        )

        val input = fields.joinToString("") {
            "${it.length}:$it"
        }

        return MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }
    }

    private fun normalize(value: JsonElement): JsonElement =
        when (value) {
            is JsonObject -> JsonObject(
                value.toSortedMap().mapValues {
                    normalize(it.value)
                }
            )
            is JsonArray -> JsonArray(
                value.map { normalize(it) }
                    .sortedBy { it.toString() }
            )
            else -> value
        }
}