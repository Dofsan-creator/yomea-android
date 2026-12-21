package org.koitharu.kotatsu.remotelist.ui

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.getTitle
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.network.ExpiredTlsAccess
import org.koitharu.kotatsu.core.network.SushiScanExpiredCertificate
import org.koitharu.kotatsu.core.ui.list.ListSelectionController
import org.koitharu.kotatsu.core.ui.util.MenuInvalidator
import org.koitharu.kotatsu.core.util.ext.addMenuProvider
import org.koitharu.kotatsu.core.util.ext.getCauseUrl
import org.koitharu.kotatsu.core.util.ext.isHttpUrl
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.core.util.ext.viewLifecycleScope
import org.koitharu.kotatsu.core.util.ext.withArgs
import org.koitharu.kotatsu.databinding.FragmentListBinding
import org.koitharu.kotatsu.filter.ui.FilterCoordinator
import org.koitharu.kotatsu.list.ui.MangaListFragment
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.remotelist.diagnostic.SourceDiagnosticRunner
import org.koitharu.kotatsu.remotelist.diagnostic.showSourceDiagnostic
import org.koitharu.kotatsu.search.domain.SearchKind
import org.koitharu.kotatsu.search.ui.MangaListActivity
import javax.inject.Inject

@AndroidEntryPoint
class RemoteListFragment : MangaListFragment(), FilterCoordinator.Owner, View.OnClickListener {

    @Inject lateinit var sourceDiagnosticRunner: dagger.Lazy<SourceDiagnosticRunner>

    override val viewModel by viewModels<RemoteListViewModel>()

    override val filterCoordinator: FilterCoordinator
        get() = viewModel.filterCoordinator

    override fun onViewBindingCreated(binding: FragmentListBinding, savedInstanceState: Bundle?) {
        super.onViewBindingCreated(binding, savedInstanceState)
        addMenuProvider(RemoteListMenuProvider())
        addMenuProvider(
            MangaSearchMenuProvider(filterCoordinator, viewModel) { isSearchMode ->
                (activity as? MangaListActivity)?.setFilterHeaderVisible(!isSearchMode)
            },
        )
        viewModel.isRandomLoading.observe(viewLifecycleOwner, MenuInvalidator(requireActivity()))
        viewModel.onOpenManga.observeEvent(viewLifecycleOwner) { router.openDetails(it) }

        viewModel.offlineCatalogue.observe(viewLifecycleOwner) { offline ->
            binding.yomeaOfflineBanner.visibility =
                if (offline) View.VISIBLE else View.GONE
        }

        viewModel.onSourceBroken.observeEvent(viewLifecycleOwner) { showSourceBrokenWarning() }
        viewModel.onCaptchaRequired.observeEvent(viewLifecycleOwner) { e ->
            viewLifecycleScope.launch {
                viewModel.setCaptchaResolving(true)
                try {
                    if (exceptionResolver.resolve(e, tryAutoResolve = true)) {
                        viewModel.onRetry()
                    }
                } finally {
                    viewModel.setCaptchaResolving(false)
                }
            }
        }
        filterCoordinator.observe().distinctUntilChangedBy { it.listFilter.isEmpty() }
            .drop(1)
            .observe(viewLifecycleOwner) {
                activity?.invalidateMenu()
            }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshCachedCovers()
    }

    override fun onScrolledToEnd() {
        viewModel.loadNextPage()
    }

    override fun onCreateActionMode(
        controller: ListSelectionController,
        menuInflater: MenuInflater,
        menu: Menu
    ): Boolean {
        menuInflater.inflate(R.menu.mode_remote, menu)
        return super.onCreateActionMode(controller, menuInflater, menu)
    }

    override fun onFilterClick(view: View?) {
        router.showFilterSheet()
    }

    override fun onEmptyActionClick() {
        if (filterCoordinator.isFilterApplied) {
            filterCoordinator.reset()
        } else {
            openInBrowser(null)
        }
    }

    override fun onFooterButtonClick() {
        val filter = filterCoordinator.snapshot().listFilter
        when {
            !filter.query.isNullOrEmpty() -> router.openSearch(filter.query.orEmpty(), SearchKind.SIMPLE)
            !filter.author.isNullOrEmpty() -> router.openSearch(filter.author.orEmpty(), SearchKind.AUTHOR)
            filter.tags.size == 1 -> router.openSearch(filter.tags.singleOrNull()?.title.orEmpty(), SearchKind.TAG)
        }
    }

    override fun onSecondaryErrorActionClick(error: Throwable) {
        openInBrowser(error.getCauseUrl())
    }

    override fun onClick(v: View?) = Unit // from Snackbar, do nothing

    private fun openInBrowser(url: String?) {
        val targetUrl = url?.takeIf { it.isHttpUrl() } ?: viewModel.sourceBrowserUrl
        if (targetUrl != null) {
            router.openBrowser(
                url = targetUrl,
                source = viewModel.source,
                title = viewModel.source.getTitle(requireContext()),
            )
        } else {
            Snackbar.make(requireViewBinding().recyclerView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT)
                .show()
        }
    }

    private fun showSourceBrokenWarning() {
        val snackbar = Snackbar.make(
            viewBinding?.recyclerView ?: return,
            R.string.source_broken_warning,
            Snackbar.LENGTH_INDEFINITE,
        )
        snackbar.setAction(R.string.got_it, this)
        snackbar.show()
    }

    private inner class RemoteListMenuProvider : MenuProvider {

        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.opt_list_remote, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
            R.id.action_yomea_source_browser -> {
                openInBrowser(null)
                true
            }

            R.id.action_yomea_source_diagnostic -> {
                if (viewModel.source is ParserMangaSource) {
                    showSourceDiagnostic(sourceDiagnosticRunner, viewModel.source.name)
                }
                true
            }

            R.id.action_yomea_expired_tls_revoke -> {
                ExpiredTlsAccess.grant.revoke()
                Snackbar.make(requireViewBinding().recyclerView, R.string.yomea_expired_tls_revoked, Snackbar.LENGTH_SHORT)
                    .show()
                true
            }

            R.id.action_source_settings -> {
                router.openSourceSettings(viewModel.source)
                true
            }

            R.id.action_random -> {
                viewModel.openRandom()
                true
            }

            R.id.action_filter -> {
                onFilterClick(null)
                true
            }

            R.id.action_filter_reset -> {
                filterCoordinator.reset()
                true
            }

            else -> false
        }

        override fun onPrepareMenu(menu: Menu) {
            super.onPrepareMenu(menu)
            menu.findItem(R.id.action_yomea_source_browser)?.isVisible = viewModel.sourceBrowserUrl != null
            menu.findItem(R.id.action_yomea_source_diagnostic)?.isVisible = viewModel.source is ParserMangaSource
            menu.findItem(R.id.action_yomea_expired_tls_revoke)?.isVisible =
                viewModel.source.name == SushiScanExpiredCertificate.SOURCE &&
                    viewModel.sourceBrowserUrl == "https://${SushiScanExpiredCertificate.HOST}/"
            menu.findItem(R.id.action_random)?.isEnabled = !viewModel.isRandomLoading.value
            menu.findItem(R.id.action_filter_reset)?.isVisible = filterCoordinator.isFilterApplied
        }
    }

    companion object {

        const val ARG_SOURCE = "provider"

        fun newInstance(source: MangaSource) = RemoteListFragment().withArgs(1) {
            putString(ARG_SOURCE, source.name)
        }
    }
}
