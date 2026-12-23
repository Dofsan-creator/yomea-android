package org.koitharu.kotatsu.core.parser

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.core.cache.CatalogueEligibility
import org.koitharu.kotatsu.core.cache.CatalogueCacheManager
import org.koitharu.kotatsu.core.cache.CatalogueCacheKey
import org.koitharu.kotatsu.core.cache.CoverIndexStore
import org.koitharu.kotatsu.core.parser.bundle.ActiveParsers
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import org.koitharu.kotatsu.core.cache.MemoryContentCache
import org.koitharu.kotatsu.core.exceptions.CloudFlareProtectedException
import org.koitharu.kotatsu.core.exceptions.InteractiveActionRequiredException
import org.koitharu.kotatsu.core.exceptions.ProxyConfigException
import org.koitharu.kotatsu.core.exceptions.SourceCleartextBlockedException
import org.koitharu.kotatsu.core.exceptions.findCleartextConsentException
import org.koitharu.kotatsu.core.exceptions.findExpiredTlsConsentException
import org.koitharu.kotatsu.core.exceptions.findExpiredTlsRejection
import org.koitharu.kotatsu.core.prefs.SourceSettings
import org.koitharu.kotatsu.parsers.MangaParser
import org.koitharu.kotatsu.parsers.core.AbstractMangaParser
import org.koitharu.kotatsu.parsers.MangaParserAuthProvider
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.exception.AuthRequiredException
import org.koitharu.kotatsu.parsers.model.Favicons
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaListFilterCapabilities
import org.koitharu.kotatsu.parsers.model.MangaListFilterOptions
import org.koitharu.kotatsu.parsers.model.MangaPage
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.model.SortOrder
import org.koitharu.kotatsu.parsers.util.runCatchingCancellable
import org.koitharu.kotatsu.parsers.util.suspendlazy.suspendLazy

class ParserMangaRepository internal constructor(
	private val parser: MangaParser,
	private val mirrorSwitcher: MirrorSwitcher,
	cache: MemoryContentCache,
    private val hasCookies: (HttpUrl) -> Boolean = { true },
    private val catalogueCacheProvider: (() -> CatalogueCacheManager)? = null,
    private val catalogueOfflineProvider: () -> Boolean = { false },
    private val coverIndexProvider: (() -> CoverIndexStore)? = null,
    private val cacheBudgetUpdater: (suspend () -> Unit)? = null,
) : CachingMangaRepository(cache), Interceptor {

	private val filterOptionsLazy = suspendLazy(Dispatchers.Default) {
		withMirrors {
			parser.getFilterOptions()
		}
	}

	override val source: ParserMangaSource
		get() = parser.source

	override val sortOrders: Set<SortOrder>
		get() = parser.availableSortOrders

	override val filterCapabilities: MangaListFilterCapabilities
		get() = parser.filterCapabilities

	override var defaultSortOrder: SortOrder
		get() = resolveDefaultSortOrder(
			saved = getConfig().defaultSortOrder,
			parserDefault = (parser as? AbstractMangaParser)?.defaultSortOrder,
			available = sortOrders,
		)
		set(value) {
			getConfig().defaultSortOrder = value
		}

	var domain: String
		get() = parser.domain
		set(value) {
			getConfig()[parser.configKeyDomain] = value
		}

	val domains: Array<out String>
		get() = parser.configKeyDomain.presetValues

	override fun intercept(chain: Interceptor.Chain): Response = parser.intercept(chain)

	override suspend fun getList(
        offset: Int,
        order: SortOrder?,
        filter: MangaListFilter?,
    ): List<Manga> = loadCatalogue(
        offset, order, filter, false,
    )

    override suspend fun getListFresh(
        offset: Int,
        order: SortOrder?,
        filter: MangaListFilter?,
    ): List<Manga> = loadCatalogue(
        offset, order, filter, true,
    )

    internal suspend fun loadCatalogueWithOrigin(
        offset: Int,
        order: SortOrder?,
        filter: MangaListFilter?,
        forceRefresh: Boolean,
    ): org.koitharu.kotatsu.core.cache.CatalogueLoadResult {
        var offline = false

        val items = loadCatalogue(
            offset, order, filter, forceRefresh,
            onOfflineCache = { offline = true },
        )

        return org.koitharu.kotatsu.core.cache.CatalogueLoadResult(
            items = items,
            offline = offline,
        )
    }

    private suspend fun loadCatalogue(
        offset: Int,
        order: SortOrder?,
        filter: MangaListFilter?,
        forceRefresh: Boolean,
        onOfflineCache: () -> Unit = {},
    ): List<Manga> {
        val generation = ActiveParsers.snapshot()
        val initialDomain = domain

        val items = loadCatalogueOriginal(
            offset,
            order,
            filter,
            forceRefresh,
            onOfflineCache,
        )

        if (ActiveParsers.snapshot() !== generation ||
            domain != initialDomain
        ) {
            return items
        }

        return restoreIndexedCovers(items)
    }

    private fun coverScopeKey(): String {
        val generation = ActiveParsers.snapshot()
        val settings = getConfig()

        val configuration = getConfigKeys().map { key ->
            val value = settings[key].toString()
            "${key.key.length}:${key.key}${value.length}:$value"
        }

        return org.koitharu.kotatsu.core.cache.CoverIndexScope.create(
            source = source.name,
            version = generation.bundle.version.toString(),
            revision = generation.bundle.revision,
            configuration = configuration,
        )
    }

    internal suspend fun restoreCachedCatalogueCovers(
        items: List<Manga>,
    ): List<Manga> = restoreIndexedCovers(items)

    private suspend fun restoreIndexedCovers(
        items: List<Manga>,
    ): List<Manga> = withContext(Dispatchers.IO) {
        if (items.isEmpty() ||
            domain !in domains ||
            items.none { it.coverUrl.isNullOrBlank() }
        ) {
            return@withContext items
        }

        val generation = ActiveParsers.snapshot()
        val initialDomain = domain

        val initialCoverScope = coverScopeKey()
        suspend fun eligible(): Boolean =
            coverScopeKey() == initialCoverScope && ActiveParsers.snapshot() === generation &&
                domain == initialDomain &&
                publicSession()

        if (!eligible()) {
            return@withContext items
        }

        val restored = try {
            val index = coverIndexProvider?.invoke()
                ?: return@withContext items

            items.map { manga ->
                val restored =
                    org.koitharu.kotatsu.core.cache.CoverIndexRestorer.restore(
                        source = manga.source.name,
                        expectedSource = source.name,
                        currentCover = manga.coverUrl,
                        currentLargeCover = manga.largeCoverUrl,
                    ) {
                        org.koitharu.kotatsu.core.cache.CoverIndexPolicy.publicEntry(
                            source.name, initialDomain, index.get(
                            source = initialCoverScope,
                            domain = initialDomain,
                            mangaId = manga.id,
                            allowedHosts =
                                org.koitharu.kotatsu.core.cache.CoverIndexPolicy.allowedHosts(
                                    source.name, initialDomain,
                                ),
                        ))
                    }

                if (restored == null) {
                    manga
                } else {
                    manga.copy(
                        coverUrl = restored.url,
                        largeCoverUrl = restored.largeUrl,
                    )
                }
            }
        } catch (_: java.io.IOException) {
            items
        } catch (_: SecurityException) {
            items
        }

        if (eligible()) restored else items
    }

    private fun publicTransportSession(isConfirmedAnonymous: Boolean = false): Boolean = try {
        CatalogueEligibility.publicSession(
            false, // Actual auth state is checked separately.
            CatalogueEligibility.cookiesMakeSessionPrivate(
                hasLoginProvider = parser.authorizationProvider != null,
                hasCookies = hasCookies(
                    HttpUrl.Builder()
                        .scheme("https")
                        .host(parser.domain)
                        .build()
                ),
                isConfirmedAnonymous = isConfirmedAnonymous,
            ),
            parser.getRequestHeaders().names(),
        )
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (_: RuntimeException) {
        false
    }

    /**
     * Whether nothing private was sent since [epoch]. That counts every cookie of every source, so it
     * only means something for a source whose cookies can be private: one with a login. The others were
     * never kept on the device, their own cookies (Cloudflare, PHP) having changed it each time.
     * With a login, it is asked of the parser again after the load whether anybody is logged in.
     */
    private fun isStillPublic(epoch: Long): Boolean =
        parser.authorizationProvider == null || confirmedAnonymous ||
            org.koitharu.kotatsu.core.cache.CatalogueSessionGuard.isUnchanged(epoch)

    /** What the parser last answered to whether nobody is logged in. */
    @Volatile
    private var confirmedAnonymous = false

    private suspend fun publicSession(): Boolean {
        if (!publicTransportSession(isConfirmedAnonymous = true)) {
            org.koitharu.kotatsu.core.cache.CatalogueCacheAudit.event(source.name, "TRANSPORT_REJECTED")
            return false
        }
        return try {
            val provider = parser.authorizationProvider
            confirmedAnonymous = provider == null || CatalogueEligibility.confirmAnonymous { provider.isAuthorized() }
            if (!confirmedAnonymous) {
                org.koitharu.kotatsu.core.cache.CatalogueCacheAudit.event(source.name, "AUTH_OR_UNKNOWN")
                false
            } else {
                val allowed = publicTransportSession(isConfirmedAnonymous = true)
                if (!allowed) org.koitharu.kotatsu.core.cache.CatalogueCacheAudit.event(source.name, "TRANSPORT_REJECTED")
                allowed
            }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            org.koitharu.kotatsu.core.cache.CatalogueCacheAudit.event(source.name, "AUTH_OR_UNKNOWN")
            false
        }
    }

    private suspend fun loadCatalogueOriginal(
        offset: Int,
        order: SortOrder?,
        filter: MangaListFilter?,
        forceRefresh: Boolean,
        onOfflineCache: () -> Unit,
    ): List<Manga> = withContext(Dispatchers.IO) {

        val actualOrder = order ?: defaultSortOrder
        val actualFilter = filter ?: MangaListFilter.EMPTY

        suspend fun fetch(): List<Manga> = withMirrors {
            parser.getList(offset, actualOrder, actualFilter)
        }

        val provider = catalogueCacheProvider
            ?: return@withContext fetch()

        val initialDomain = domain
        if (!CatalogueEligibility.publicFilter(actualFilter) || offset < 0 ||
            initialDomain !in domains
        ) {
            org.koitharu.kotatsu.core.cache.CatalogueCacheAudit.event(source.name, "FILTER_OR_DOMAIN_REJECTED")
            return@withContext fetch()
        }
        if (!publicSession()) return@withContext fetch()
        var anonymousAfterFetch = true

        try {
            cacheBudgetUpdater?.invoke()
        } catch (_: java.io.IOException) {
            return@withContext fetch()
        } catch (_: SecurityException) {
            return@withContext fetch()
        }

        val generation = ActiveParsers.snapshot()

        if (ActiveParsers.findSource(source.name) == null) {
            return@withContext fetch()
        }

        // Configuration effective, sans journaliser les valeurs.
        fun configuration(): String {
            val settings = getConfig()

            val values = getConfigKeys()
                .map { key ->
                    key.key + "=" + settings[key].toString()
                }
                .sorted()

            return values.joinToString("") {
                "${it.length}:$it"
            }.ifEmpty { "default" }
        }

        val initialConfig = configuration()
        val privacyEpoch = org.koitharu.kotatsu.core.cache.CatalogueSessionGuard.snapshot()

        val key = CatalogueCacheKey.create(
            source = source.name,
            parserRevision = "${generation.bundle.version}:${generation.bundle.revision}",
            domain = initialDomain,
            configurationFingerprint = initialConfig,
            offset = offset,
            order = actualOrder,
            filter = actualFilter,
        )

        fun isCurrent(): Boolean =
            ActiveParsers.snapshot() === generation &&
                ActiveParsers.findSource(source.name) != null &&
                domain == initialDomain &&
                anonymousAfterFetch &&
                publicTransportSession(confirmedAnonymous) &&
                configuration() == initialConfig &&
                isStillPublic(privacyEpoch)

        provider().load(
            key = key,
            source = source.name,
            forceRefresh = forceRefresh,
            allowOfflineFallback = false,
            isOffline = catalogueOfflineProvider,
            isCurrent = { isCurrent() },
            onOfflineCache = onOfflineCache,
            fetch = {
                val result = fetch()
                // If a parser acquired a session during the fetch, return the online
                // result normally, but prevent persistent writes.
                anonymousAfterFetch = publicSession()
                result
            },
        )
    }

	override suspend fun getPagesImpl(
		chapter: MangaChapter
	): List<MangaPage> = withMirrors {
		parser.getPages(chapter)
	}

	override suspend fun getPageUrl(page: MangaPage): String = withMirrors {
		parser.getPageUrl(page).also { result ->
			check(result.isNotEmpty()) { "Page url is empty" }
		}
	}

	override suspend fun getFilterOptions(): MangaListFilterOptions = filterOptionsLazy.get()

	suspend fun getFavicons(): Favicons = withMirrors {
		parser.getFavicons()
	}

	override suspend fun getRelatedMangaImpl(seed: Manga): List<Manga> = parser.getRelatedManga(seed)

    override suspend fun getDetailsImpl(manga: Manga): Manga =
        withContext(Dispatchers.IO) {
            val initialDomain = domain
            val generation = ActiveParsers.snapshot()

            if (initialDomain !in domains) {
                return@withContext withMirrors { parser.getDetails(manga) }
            }
            val initialCoverScope = coverScopeKey()
            val privacyEpoch = org.koitharu.kotatsu.core.cache.CatalogueSessionGuard.snapshot()
            suspend fun eligible(): Boolean =
                coverScopeKey() == initialCoverScope &&
                    initialDomain in domains &&
                    domain == initialDomain &&
                    ActiveParsers.snapshot() === generation &&
                    publicSession() &&
                    isStillPublic(privacyEpoch)

            val canStore = eligible()

            val details = withMirrors {
                parser.getDetails(manga)
            }

            if (canStore &&
                eligible() &&
                details.id == manga.id &&
                details.source.name == source.name
            ) {
                saveForOffline(details)
                val cover = org.koitharu.kotatsu.core.cache.CoverIndexPolicy.publicCover(source.name, initialDomain, details.coverUrl)
                if (!cover.isNullOrBlank()) {
                    try {
                        cacheBudgetUpdater?.invoke()
                        if (!eligible()) return@withContext details
                        coverIndexProvider?.invoke()?.put(
                            source = initialCoverScope,
                            domain = initialDomain,
                            mangaId = details.id,
                            coverUrl = cover,
                            largeCoverUrl = org.koitharu.kotatsu.core.cache.CoverIndexPolicy.publicCover(source.name, initialDomain, details.largeCoverUrl),
                            allowedHosts =
                                org.koitharu.kotatsu.core.cache.CoverIndexPolicy.allowedHosts(
                                    source.name, initialDomain,
                                ),
                        )
                    } catch (_: java.io.IOException) {
                        // A cache failure must not break details.
                    } catch (_: SecurityException) {
                        // Storage unavailable.
                    }
                }
            }

            details
        }

    private suspend fun saveForOffline(details: Manga) {
        try {
            cacheBudgetUpdater?.invoke()
            catalogueCacheProvider?.invoke()?.saveDetails(details)
        } catch (_: java.io.IOException) {
            // A cache failure must not break details.
        } catch (_: SecurityException) {
            // Storage unavailable.
        }
    }

    /**
     * The title as it was last loaded, when [error] says that there is no connection. An error of the
     * site itself is never covered by an old copy.
     */
    suspend fun getOfflineDetails(manga: Manga, error: Throwable): Manga? {
        val ioError = generateSequence(error) { it.cause }.take(8)
            .firstNotNullOfOrNull { it as? java.io.IOException } ?: return null
        if (!org.koitharu.kotatsu.core.cache.isNetworkUnreachable(ioError, catalogueOfflineProvider) ||
            !catalogueOfflineProvider() || !publicSession()
        ) {
            return null
        }
        return runCatchingCancellable {
            catalogueCacheProvider?.invoke()?.loadDetails(source.name, manga.id)
        }.getOrNull()
    }

	fun getAuthProvider(): MangaParserAuthProvider? = parser.authorizationProvider

	fun getRequestHeaders() = parser.getRequestHeaders()

	fun getConfigKeys(): List<ConfigKey<*>> = ArrayList<ConfigKey<*>>().also {
		parser.onCreateConfig(it)
	}

	fun getAvailableMirrors(): List<String> {
		return parser.configKeyDomain.presetValues.toList()
	}

	fun isSlowdownEnabled(): Boolean {
		return getConfig().isSlowdownEnabled
	}

	fun getConfig() = parser.config as SourceSettings

	private suspend fun <T : Any> withMirrors(block: suspend () -> T): T {
		if (!mirrorSwitcher.isEnabled) {
			return block()
		}
		val initialResult = runCatchingCancellable { block() }
		val failure = initialResult.exceptionOrNull()
		if (failure?.findExpiredTlsConsentException() != null || failure?.findExpiredTlsRejection() != null ||
			failure?.findCleartextConsentException() != null ||
			failure is SourceCleartextBlockedException || failure?.cause is SourceCleartextBlockedException
		) return initialResult.getOrThrow()
		if (initialResult.isValidResult()) {
			return initialResult.getOrThrow()
		}
		val newResult = mirrorSwitcher.trySwitchMirror(this, block)
		return newResult ?: initialResult.getOrThrow()
	}

	private fun Result<Any>.isValidResult() = fold(
		onSuccess = {
			when (it) {
				is Collection<*> -> it.isNotEmpty()
				else -> true
			}
		},
		onFailure = {
			when (it.cause) {
				is CloudFlareProtectedException,
				is AuthRequiredException,
				is InteractiveActionRequiredException,
				is ProxyConfigException -> true

				else -> false
			}
		},
	)
}

/**
 * Default sort order of a source list (0.2.8, point 6): the user's saved choice, otherwise the
 * order the parser itself falls back to, otherwise the first order the source offers.
 */
internal fun resolveDefaultSortOrder(
	saved: SortOrder?,
	parserDefault: SortOrder?,
	available: Set<SortOrder>,
): SortOrder = saved
	?: parserDefault?.takeIf { it in available }
	?: available.first()
