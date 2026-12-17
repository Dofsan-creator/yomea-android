package org.koitharu.kotatsu.discover.domain

import org.koitharu.kotatsu.core.model.MangaSourceInfo
import org.koitharu.kotatsu.core.model.getLocale
import org.koitharu.kotatsu.core.model.isNsfw
import org.koitharu.kotatsu.core.model.isTextContentType
import org.koitharu.kotatsu.core.model.unwrap
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.explore.data.MangaSourcesRepository
import org.koitharu.kotatsu.explore.data.SourcePresetsRepository
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import javax.inject.Inject

class DiscoverSourcePolicy @Inject constructor(
	private val sources: MangaSourcesRepository,
	private val presets: SourcePresetsRepository,
	private val settings: AppSettings,
) {
	suspend fun snapshot(): DiscoverCatalogSnapshot {
		val preset = settings.activeSourcePresetId.takeIf { it != 0L }?.let { presets.getById(it) }
		val entries = if (preset != null) sources.getPresetSources(preset) else sources.getEnabledSources()
			.map { it as? MangaSourceInfo ?: MangaSourceInfo(it, true, false) }
		return DiscoverCatalogSnapshot(entries, settings.discoverPrimaryLanguage, preset?.id ?: 0L)
	}
}

data class DiscoverCatalogSnapshot(
	val sources: List<MangaSourceInfo>,
	val language: String,
	val presetId: Long,
) {
	private val byName = sources.associateBy { it.name }
	val pinned = sources.filter { it.isPinned }
	val languages = sources.mapNotNull { it.getLocale()?.language?.takeIf(String::isNotBlank) }.distinct().sorted()
	val key = buildString {
		append(presetId).append(':').append(language)
		sources.sortedBy { it.name }.forEach { append('|').append(it.name).append(':').append(it.isPinned) }
	}
	fun contains(source: MangaSource) = source.name in byName
	fun priority(source: MangaSource): Int = score(source.getLocale()?.language, language, byName[source.name]?.isPinned == true)
	fun weight(source: MangaSource): Double = 1.0 + priority(source) * 0.35

	fun prefer(works: List<Manga>): List<Manga> = works.filter { contains(it.source) }
		.sortedByDescending { priority(it.source) }

	fun select(type: ContentType?, used: List<MangaSource>, limit: Int): List<MangaSource> {
		val usage = used.mapIndexed { index, source -> source.name to index }.toMap()
		val eligible = sources.filter { source ->
			if (source.isNsfw()) false else {
				val sourceType = (source.unwrap() as? ParserMangaSource)?.contentType
				when {
					type == null -> true
					type.isTextContentType() -> sourceType == type
					else -> !sourceType.isTextContentType()
				}
			}
		}.sortedWith(compareByDescending<MangaSourceInfo> { priority(it) }.thenBy { usage[it.name] ?: Int.MAX_VALUE })
		if (eligible.size <= limit) return eligible
		val (primary, secondary) = eligible.partition { it.getLocale()?.language == language }
		val secondarySlots = minOf(2, secondary.size, limit / 4)
		if (primary.isEmpty() || secondarySlots == 0) return eligible.take(limit)
		val chosen = primary.take(limit - secondarySlots) + secondary.take(secondarySlots)
		val names = chosen.mapTo(HashSet()) { it.name }
		return (chosen + eligible.filterNot { it.name in names }).take(limit)
	}

	companion object {
		fun score(sourceLanguage: String?, primaryLanguage: String, pinned: Boolean): Int =
			(if (!sourceLanguage.isNullOrBlank() && sourceLanguage == primaryLanguage) 4 else 0) + (if (pinned) 2 else 0)
	}
}
