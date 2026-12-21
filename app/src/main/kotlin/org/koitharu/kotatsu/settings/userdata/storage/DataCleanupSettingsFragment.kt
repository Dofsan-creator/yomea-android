package org.koitharu.kotatsu.settings.userdata.storage

import javax.inject.Inject
import org.koitharu.kotatsu.core.parser.MangaRepository
import org.koitharu.kotatsu.core.cache.CatalogueCacheBudget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.preference.ListPreference
import androidx.lifecycle.lifecycleScope
import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.preference.Preference
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.StateFlow
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.exceptions.resolve.SnackbarErrorObserver
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.ui.BasePreferenceFragment
import org.koitharu.kotatsu.core.ui.dialog.buildAlertDialog
import org.koitharu.kotatsu.core.ui.util.ReversibleActionObserver
import org.koitharu.kotatsu.core.util.FileSize
import org.koitharu.kotatsu.core.util.ext.getQuantityStringSafe
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.local.data.CacheDir

@AndroidEntryPoint
class DataCleanupSettingsFragment : BasePreferenceFragment(R.string.data_removal) {

    private val viewModel by viewModels<DataCleanupSettingsViewModel>()
    private val loadingPrefs = HashSet<String>()

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.pref_data_cleanup)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindYomeaCacheCapacity()
        bindYomeaCacheCategories()
        findPreference<Preference>(AppSettings.KEY_PAGES_CACHE_CLEAR)?.bindBytesSizeSummary(checkNotNull(viewModel.cacheSizes[CacheDir.PAGES])) { viewModel.pageLimit }
        findPreference<Preference>(AppSettings.KEY_THUMBS_CACHE_CLEAR)?.bindBytesSizeSummary(checkNotNull(viewModel.cacheSizes[CacheDir.THUMBS])) { viewModel.thumbnailLimit }
        findPreference<Preference>(AppSettings.KEY_HTTP_CACHE_CLEAR)?.bindBytesSizeSummary(viewModel.httpCacheSize) { viewModel.httpLimit }
        findPreference<Preference>(AppSettings.KEY_SEARCH_HISTORY_CLEAR)?.let { pref ->
            viewModel.searchHistoryCount.observe(viewLifecycleOwner) {
                pref.summary = if (it < 0) {
                    view.context.getString(R.string.loading_)
                } else {
                    pref.context.resources.getQuantityStringSafe(R.plurals.items, it, it)
                }
            }
        }
        findPreference<Preference>(AppSettings.KEY_UPDATES_FEED_CLEAR)?.let { pref ->
            viewModel.feedItemsCount.observe(viewLifecycleOwner) {
                pref.summary = if (it < 0) {
                    view.context.getString(R.string.loading_)
                } else {
                    pref.context.resources.getQuantityStringSafe(R.plurals.items, it, it)
                }
            }
        }
        findPreference<Preference>(AppSettings.KEY_WEBVIEW_CLEAR)?.isVisible = viewModel.isBrowserDataCleanupEnabled

        viewModel.loadingKeys.observe(viewLifecycleOwner) { keys ->
            loadingPrefs.addAll(keys)
            loadingPrefs.forEach { prefKey ->
                findPreference<Preference>(prefKey)?.isEnabled = prefKey !in keys
            }
        }
        viewModel.onError.observeEvent(viewLifecycleOwner, SnackbarErrorObserver(listView, this))
        viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(listView))
        viewModel.onChaptersCleanedUp.observeEvent(viewLifecycleOwner, ::onChaptersCleanedUp)
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean = when (preference.key) {
        AppSettings.KEY_COOKIES_CLEAR -> {
            clearCookies()
            true
        }

        AppSettings.KEY_SEARCH_HISTORY_CLEAR -> {
            clearSearchHistory()
            true
        }

        AppSettings.KEY_PAGES_CACHE_CLEAR -> {
            viewModel.clearCache(preference.key, CacheDir.PAGES)
            true
        }

        AppSettings.KEY_THUMBS_CACHE_CLEAR -> {
            viewModel.clearCache(preference.key, CacheDir.THUMBS)
            true
        }

        AppSettings.KEY_HTTP_CACHE_CLEAR -> {
            viewModel.clearHttpCache()
            true
        }

        AppSettings.KEY_CHAPTERS_CLEAR -> {
            cleanupChapters()
            true
        }

        AppSettings.KEY_WEBVIEW_CLEAR -> {
            viewModel.clearBrowserData()
            true
        }

        AppSettings.KEY_CLEAR_MANGA_DATA -> {
            viewModel.clearMangaData()
            true
        }

        AppSettings.KEY_UPDATES_FEED_CLEAR -> {
            viewModel.clearUpdatesFeed()
            true
        }

        else -> super.onPreferenceTreeClick(preference)
    }

    private fun onChaptersCleanedUp(result: Pair<Int, Long>) {
        val c = context ?: return
        val text = if (result.first == 0 && result.second == 0L) {
            c.getString(R.string.no_chapters_deleted)
        } else {
            c.getString(
                R.string.chapters_deleted_pattern,
                c.resources.getQuantityStringSafe(R.plurals.chapters, result.first, result.first),
                FileSize.BYTES.format(c, result.second),
            )
        }
        Snackbar.make(listView, text, Snackbar.LENGTH_SHORT).show()
    }

    private fun Preference.bindBytesSizeSummary(stateFlow: StateFlow<Long>, limit: () -> Long?) {
        stateFlow.observe(viewLifecycleOwner) { size ->
            summary = if (size < 0) {
                context.getString(R.string.computing_)
            } else {
                val used = FileSize.BYTES.format(context, size)
                limit()?.let { "$used / ${FileSize.BYTES.format(context, it)}" } ?: used
            }
        }
    }

    private fun clearSearchHistory() {
        buildAlertDialog(context ?: return) {
            setTitle(R.string.clear_search_history)
            setMessage(R.string.text_clear_search_history_prompt)
            setNegativeButton(android.R.string.cancel, null)
            setPositiveButton(R.string.clear) { _, _ ->
                viewModel.clearSearchHistory()
            }
        }.show()
    }

    private fun clearCookies() {
        buildAlertDialog(context ?: return) {
            setTitle(R.string.clear_cookies)
            setMessage(R.string.text_clear_cookies_prompt)
            setNegativeButton(android.R.string.cancel, null)
            setPositiveButton(R.string.clear) { _, _ ->
                viewModel.clearCookies()
            }
        }.show()
    }

    private fun cleanupChapters() {
        buildAlertDialog(context ?: return) {
            setTitle(R.string.delete_read_chapters)
            setMessage(R.string.delete_read_chapters_prompt)
            setNegativeButton(android.R.string.cancel, null)
            setPositiveButton(R.string.delete) { _, _ ->
                viewModel.cleanupChapters()
            }
        }.show()
    }

    @Inject
    lateinit var yomeaRepositoryFactory: MangaRepository.Factory

    private fun bindYomeaCacheCategories() {
        val thumbnails = findPreference<Preference>(
            AppSettings.KEY_THUMBS_CACHE_CLEAR
        )
        val pages = findPreference<Preference>(
            AppSettings.KEY_PAGES_CACHE_CLEAR
        )
        val network = findPreference<Preference>(
            AppSettings.KEY_HTTP_CACHE_CLEAR
        )

        thumbnails?.setTitle(R.string.yomea_cache_covers)
        pages?.setTitle(R.string.yomea_cache_pages)
        network?.setTitle(R.string.yomea_cache_network)

        val group = thumbnails?.parent ?: preferenceScreen

        fun addCache(
            key: String,
            titleRes: Int,
            size: StateFlow<Long>,
            limit: () -> Long? = { null },
            action: () -> Unit,
        ) {
            val pref = findPreference<Preference>(key)
                ?: Preference(requireContext()).apply {
                    this.key = key
                    isPersistent = false
                    layoutResource = R.layout.preference_yomea_card
                    group.addPreference(this)
                }

            pref.setTitle(titleRes)
            pref.bindBytesSizeSummary(size, limit)

            pref.setOnPreferenceClickListener {
                buildAlertDialog(requireContext()) {
                    setTitle(titleRes)
                    setMessage(R.string.yomea_cache_clear_confirm)
                    setNegativeButton(android.R.string.cancel, null)
                    setPositiveButton(R.string.clear) { _, _ ->
                        action()
                    }
                }.show()
                true
            }
        }

        addCache(
            key = "yomea_clear_favicons",
            titleRes = R.string.yomea_cache_favicons,
            size = checkNotNull(viewModel.cacheSizes[CacheDir.FAVICONS]),
            limit = { viewModel.faviconLimit },
        ) {
            viewModel.clearCache("yomea_clear_favicons", CacheDir.FAVICONS)
        }

        addCache(
            key = "yomea_clear_catalogues",
            titleRes = R.string.yomea_cache_catalogues,
            size = viewModel.catalogueSize,
        ) {
            viewModel.clearYomeaCatalogueCache("yomea_clear_catalogues")
        }

        addCache(
            key = "yomea_clear_cover_index",
            titleRes = R.string.yomea_cache_cover_index,
            size = viewModel.coverIndexSize,
        ) {
            viewModel.clearYomeaCoverIndex("yomea_clear_cover_index")
        }

        addCache(
            key = "yomea_clear_text",
            titleRes = R.string.yomea_cache_text,
            size = checkNotNull(viewModel.cacheSizes[CacheDir.TEXT]),
        ) {
            viewModel.clearCache("yomea_clear_text", CacheDir.TEXT)
        }

        viewModel.refreshYomeaCacheSizes()
    }

    private fun bindYomeaCacheCapacity() {
        val controller = yomeaRepositoryFactory.catalogueCacheController
        val sizes = CatalogueCacheBudget.supportedSizes

        val capacity = (findPreference<ListPreference>("yomea_cache_capacity")
            ?: ListPreference(requireContext())).apply {
            key = "yomea_cache_capacity"
            isPersistent = false
            title = getString(R.string.yomea_cache_capacity_title)
            dialogTitle = title
            layoutResource = R.layout.preference_yomea_card
            order = -100

            entries = sizes.map {
                "$it MiB"
            }.toTypedArray()

            entryValues = sizes.map {
                it.toString()
            }.toTypedArray()

            value = controller.configuredMiB().toString()

            summary = getString(
                R.string.yomea_cache_capacity_summary,
                controller.configuredMiB(),
            )
        }

        fun show(state: org.koitharu.kotatsu.core.cache.CatalogueCacheController.State) {
            fun size(bytes: Long) = FileSize.BYTES.format(capacity.context, bytes)
            capacity.summary = getString(
                R.string.yomea_cache_measured, state.configuredMiB,
                size(state.catalogueBytes), size(state.catalogueLimit),
                size(state.coverIndexBytes), size(state.coverIndexLimit),
            )
        }

        capacity.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                show(controller.applyBudget())
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                capacity.summary = getString(R.string.yomea_cache_capacity_error)
            } finally {
                capacity.isEnabled = true
            }
        }
        capacity.setOnPreferenceChangeListener { _, newValue ->
            val selected = newValue.toString().toIntOrNull()

            if (selected != null && selected in sizes) {
                capacity.isEnabled = false

                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        val state = controller.setCapacity(selected)

                        capacity.value =
                            state.configuredMiB.toString()

                        show(state)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        capacity.value =
                            controller.configuredMiB().toString()

                        capacity.summary = getString(
                            R.string.yomea_cache_capacity_error,
                        )
                    } finally {
                        capacity.isEnabled = true
                    }
                }
            }

            false
        }

        if (preferenceScreen.findPreference<Preference>(
                capacity.key
            ) == null
        ) {
            preferenceScreen.addPreference(capacity)
        }
    }

}
