package org.koitharu.kotatsu.explore.ui

import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.appcompat.view.ActionMode
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.util.Locale
import org.koitharu.kotatsu.discover.domain.DiscoverCatalogSnapshot
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.exceptions.resolve.SnackbarErrorObserver
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.parser.external.ExternalMangaSource
import org.koitharu.kotatsu.core.ui.BaseFragment
import org.koitharu.kotatsu.core.ui.dialog.BigButtonsAlertDialog
import org.koitharu.kotatsu.core.ui.list.ListSelectionController
import org.koitharu.kotatsu.core.ui.list.OnListItemClickListener
import org.koitharu.kotatsu.core.ui.util.RecyclerViewOwner
import org.koitharu.kotatsu.core.ui.util.ReversibleActionObserver
import org.koitharu.kotatsu.core.util.ext.addMenuProvider
import org.koitharu.kotatsu.core.util.ext.consumeAllSystemBarsInsets
import org.koitharu.kotatsu.core.util.ext.findAppCompatDelegate
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent
import org.koitharu.kotatsu.core.util.ext.systemBarsInsets
import org.koitharu.kotatsu.databinding.FragmentExploreBinding
import org.koitharu.kotatsu.explore.ui.adapter.ExploreAdapter
import org.koitharu.kotatsu.explore.ui.preset.SourcePresetListActivity
import org.koitharu.kotatsu.explore.ui.adapter.ExploreListEventListener
import org.koitharu.kotatsu.explore.ui.model.MangaSourceItem
import org.koitharu.kotatsu.list.ui.adapter.TypedListSpacingDecoration
import org.koitharu.kotatsu.list.ui.model.ListHeader
import org.koitharu.kotatsu.parsers.model.Manga
import org.koitharu.kotatsu.parsers.model.ParserMangaSource

@AndroidEntryPoint
class ExploreFragment :
	BaseFragment<FragmentExploreBinding>(),
	RecyclerViewOwner,
	ExploreListEventListener,
	OnListItemClickListener<MangaSourceItem>, ListSelectionController.Callback {

	private val viewModel by viewModels<ExploreViewModel>()
	private var exploreAdapter: ExploreAdapter? = null
	private var sourceSelectionController: ListSelectionController? = null
	private var randomSnackbar: Snackbar? = null

	override val recyclerView: RecyclerView?
		get() = viewBinding?.recyclerView

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentExploreBinding {
		return FragmentExploreBinding.inflate(inflater, container, false)
	}

	override fun onViewBindingCreated(binding: FragmentExploreBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		// On its own screen the bar already carries the title
		val hasOwnTitle = activity !is SourcesActivity
		binding.sourcesEyebrow.isVisible = hasOwnTitle
		binding.sourcesTitle.isVisible = hasOwnTitle
		exploreAdapter = ExploreAdapter(this, this, onPin = { item ->
			viewModel.setSourcesPinned(listOf(item.source), !item.source.isPinned)
		}) { manga, _ ->
			router.openDetails(manga)
		}
		sourceSelectionController = ListSelectionController(
			appCompatDelegate = checkNotNull(findAppCompatDelegate()),
			decoration = SourceSelectionDecoration(binding.root.context),
			registryOwner = this,
			callback = this,
		)
		with(binding.recyclerView) {
			adapter = exploreAdapter
			setHasFixedSize(true)
			addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
				updateGridColumns(this)
			}
			addItemDecoration(TypedListSpacingDecoration(context, false))
			checkNotNull(sourceSelectionController).attachToRecyclerView(this)
		}
		binding.sourcesSearch.setText(viewModel.sourceQuery.value)
		binding.sourcesSearch.doAfterTextChanged { viewModel.searchSources(it?.toString().orEmpty()) }
		binding.sourcesPinned.setOnClickListener { viewModel.togglePinnedOnly() }
		viewModel.pinnedOnly.observe(viewLifecycleOwner) { pinned ->
			binding.sourcesPinned.setText(if (pinned) R.string.yomea_sources_pinned_only else R.string.yomea_sources_all)
			binding.sourcesPinned.isChecked = pinned
		}
		binding.sourcesGroup.setOnClickListener { showPresetsPopup(it) }
		binding.sourcesGroupsManage.setOnClickListener { startActivity(Intent(requireContext(), SourcePresetListActivity::class.java)) }
		binding.sourcesCatalog.setOnClickListener { router.openSourcesCatalog() }
		binding.sourcesRecommendations.setOnClickListener { router.openSuggestions() }
		binding.sourcesLanguage.setOnClickListener { chooseLanguage() }
		binding.sourcesLayout.setOnClickListener { viewModel.toggleGrid() }
		viewModel.catalogue.observe(viewLifecycleOwner, ::showCatalogue)
		viewModel.activePreset.observe(viewLifecycleOwner) { preset ->
			binding.sourcesGroup.text = preset?.title ?: getString(R.string.explore_default_sources)
		}
		addMenuProvider(ExploreMenuProvider(router, viewModel))
		viewModel.isRandomLoading.observe(viewLifecycleOwner) { loading ->
			activity?.invalidateOptionsMenu()
			randomSnackbar?.dismiss()
			randomSnackbar = if (loading) {
				Snackbar.make(binding.recyclerView, R.string.explore_random_loading, Snackbar.LENGTH_INDEFINITE).also { it.show() }
			} else null
		}
		viewModel.content.observe(viewLifecycleOwner, checkNotNull(exploreAdapter))
		viewModel.onError.observeEvent(viewLifecycleOwner, SnackbarErrorObserver(binding.recyclerView, this))
		viewModel.onOpenManga.observeEvent(viewLifecycleOwner, ::onOpenManga)
		viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(binding.recyclerView))
		viewModel.isGrid.observe(viewLifecycleOwner, ::onGridModeChanged)
		viewModel.onShowSuggestionsTip.observeEvent(viewLifecycleOwner) {
			showSuggestionsTip()
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val barsInsets = insets.systemBarsInsets
		val basePadding = v.resources.getDimensionPixelOffset(R.dimen.list_spacing_normal)
		viewBinding?.sourcesControls?.updatePadding(left = barsInsets.left + basePadding, right = barsInsets.right + basePadding)
		viewBinding?.recyclerView?.let { recycler ->
			recycler.setPadding(
				barsInsets.left + basePadding,
				basePadding,
				barsInsets.right + basePadding,
				barsInsets.bottom + basePadding,
			)
			updateGridColumns(recycler)
		}
		return insets.consumeAllSystemBarsInsets()
	}

	override fun onDestroyView() {
		randomSnackbar?.dismiss()
		randomSnackbar = null
		super.onDestroyView()
		sourceSelectionController = null
		exploreAdapter = null
	}

	override fun onListHeaderClick(item: ListHeader, view: View) {
		if (item.payload == R.id.nav_suggestions) {
			router.openSuggestions()
		} else if (viewModel.isAllSourcesEnabled.value) {
			router.openManageSources()
		} else {
			router.openSourcesCatalog()
		}
	}

	override fun onClick(v: View) {
		when (v.id) {
			R.id.button_more -> router.openSuggestions()
			R.id.button_wrap -> router.showWrapAnnouncement()
		}
	}

	private fun languageName(code: String): String = Locale.forLanguageTag(code)
		.getDisplayLanguage(Locale.getDefault()).ifBlank { code }

	private fun showCatalogue(catalog: DiscoverCatalogSnapshot) {
		val binding = viewBinding ?: return
		binding.sourcesCount.text = getString(R.string.yomea_sources_count, catalog.sources.size, catalog.pinned.size)
		binding.sourcesLanguage.text = getString(R.string.yomea_discover_language_value, languageName(catalog.language))
	}

	private fun chooseLanguage() {
		val catalog = viewModel.catalogue.value
		val choices = (catalog.languages + catalog.language).filter { it.isNotBlank() }.distinct()
		if (choices.isEmpty()) { router.openSourcesCatalog(); return }
		MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.yomea_discover_language_title)
			.setSingleChoiceItems(choices.map(::languageName).toTypedArray(), choices.indexOf(catalog.language)) { dialog, index ->
				viewModel.setPrimaryLanguage(choices[index])
				dialog.dismiss()
			}.setNegativeButton(android.R.string.cancel, null).show()
	}

	private fun showPresetsPopup(anchor: View) {
		val presets = viewModel.presets.value
		val popup = PopupMenu(requireContext(), anchor)
		val group = 1
		popup.menu.add(group, 0, 0, R.string.explore_default_sources)
		presets.forEachIndexed { index, preset ->
			popup.menu.add(group, index + 1, index + 1, preset.title)
		}
		popup.menu.setGroupCheckable(group, true, true)
		val selectedIndex = presets.indexOfFirst { it.id == viewModel.activePresetId }
		popup.menu.findItem(selectedIndex + 1)?.isChecked = true
		popup.setOnMenuItemClickListener { menuItem ->
			val position = menuItem.itemId
			viewModel.setActivePreset(if (position == 0) 0L else presets[position - 1].id)
			true
		}
		popup.show()
	}

	override fun onItemClick(item: MangaSourceItem, view: View) {
		if (sourceSelectionController?.onItemClick(item.id) == true) {
			return
		}
		router.openList(item.source.mangaSource, null, null)
	}

	override fun onItemLongClick(item: MangaSourceItem, view: View): Boolean {
		return sourceSelectionController?.onItemLongClick(view, item.id) == true
	}

	override fun onItemContextClick(item: MangaSourceItem, view: View): Boolean {
		return sourceSelectionController?.onItemContextClick(view, item.id) == true
	}

	override fun onRetryClick(error: Throwable) = Unit

	override fun onEmptyActionClick() {
		when {
			viewModel.activePreset.value != null -> startActivity(Intent(requireContext(), SourcePresetListActivity::class.java))
			viewModel.isAllSourcesEnabled.value -> router.openManageSources()
			else -> router.openSourcesCatalog()
		}
	}

	override fun onSelectionChanged(controller: ListSelectionController, count: Int) {
		viewBinding?.recyclerView?.invalidateItemDecorations()
	}

	override fun onCreateActionMode(
		controller: ListSelectionController,
		menuInflater: MenuInflater,
		menu: Menu
	): Boolean {
		menuInflater.inflate(R.menu.mode_source, menu)
		return true
	}

	override fun onPrepareActionMode(controller: ListSelectionController, mode: ActionMode?, menu: Menu): Boolean {
		val selectedSources = viewModel.sourcesSnapshot(controller.peekCheckedIds())
		val isSingleSelection = selectedSources.size == 1
		menu.findItem(R.id.action_settings).isVisible = isSingleSelection
		menu.findItem(R.id.action_shortcut).isVisible = isSingleSelection
		menu.findItem(R.id.action_pin).isVisible = selectedSources.all { !it.isPinned }
		menu.findItem(R.id.action_unpin).isVisible = selectedSources.all { it.isPinned }
		menu.findItem(R.id.action_disable)?.isVisible = !viewModel.isAllSourcesEnabled.value &&
			selectedSources.all { it.mangaSource is ParserMangaSource }
		menu.findItem(R.id.action_delete)?.isVisible = selectedSources.all { it.mangaSource is ExternalMangaSource }
		return super.onPrepareActionMode(controller, mode, menu)
	}

	override fun onActionItemClicked(controller: ListSelectionController, mode: ActionMode?, item: MenuItem): Boolean {
		val selectedSources = viewModel.sourcesSnapshot(controller.peekCheckedIds())
		if (selectedSources.isEmpty()) {
			return false
		}
		when (item.itemId) {
			R.id.action_settings -> {
				val source = selectedSources.singleOrNull() ?: return false
				router.openSourceSettings(source)
				mode?.finish()
			}

			R.id.action_disable -> {
				viewModel.disableSources(selectedSources)
				mode?.finish()
			}

			R.id.action_delete -> {
				selectedSources.forEach {
					(it.mangaSource as? ExternalMangaSource)?.let { uninstallExternalSource(it) }
				}
				mode?.finish()
			}

			R.id.action_shortcut -> {
				val source = selectedSources.singleOrNull() ?: return false
				viewModel.requestPinShortcut(source)
				mode?.finish()
			}

			R.id.action_pin -> {
				viewModel.setSourcesPinned(selectedSources, isPinned = true)
				mode?.finish()
			}

			R.id.action_unpin -> {
				viewModel.setSourcesPinned(selectedSources, isPinned = false)
				mode?.finish()
			}

			else -> return false
		}
		return true
	}

	private fun onOpenManga(manga: Manga) {
		router.openDetails(manga)
	}

	private fun onGridModeChanged(isGrid: Boolean) {
		val binding = viewBinding ?: return
		binding.sourcesLayout.setIconResource(if (isGrid) R.drawable.ic_list else R.drawable.ic_grid)
		binding.sourcesLayout.contentDescription = getString(if (isGrid) R.string.yomea_sources_list_view else R.string.yomea_sources_grid_view)
		val recycler = binding.recyclerView
		val old = recycler.layoutManager as? LinearLayoutManager
		if (old != null && (old is GridLayoutManager) == isGrid) {
			updateGridColumns(recycler)
			return
		}
		val first = old?.findFirstVisibleItemPosition() ?: RecyclerView.NO_POSITION
		val offset = if (old != null && first != RecyclerView.NO_POSITION) {
			old.findViewByPosition(first)?.let { old.getDecoratedTop(it) - recycler.paddingTop } ?: 0
		} else 0
		val next = if (isGrid) {
			GridLayoutManager(requireContext(), gridColumnCount(recycler)).also { lm ->
				lm.spanSizeLookup = ExploreGridSpanSizeLookup(checkNotNull(exploreAdapter), lm)
			}
		} else {
			LinearLayoutManager(requireContext())
		}
		recycler.layoutManager = next
		if (first != RecyclerView.NO_POSITION) next.scrollToPositionWithOffset(first, offset)
	}

	private fun gridColumnCount(recycler: RecyclerView): Int = exploreGridColumnCount(
		contentWidth = recycler.width - recycler.paddingLeft - recycler.paddingRight,
		minItemWidth = resources.getDimensionPixelSize(R.dimen.explore_grid_width),
		fontScale = resources.configuration.fontScale,
	)

	private fun updateGridColumns(recycler: RecyclerView) {
		val manager = recycler.layoutManager as? GridLayoutManager ?: return
		if (recycler.width <= 0) return
		val count = gridColumnCount(recycler)
		if (count == manager.spanCount) return
		manager.spanCount = count
		manager.spanSizeLookup.invalidateSpanIndexCache()
		manager.spanSizeLookup.invalidateSpanGroupIndexCache()
	}

	private fun showSuggestionsTip() {
		val listener = DialogInterface.OnClickListener { _, which ->
			viewModel.respondSuggestionTip(which == DialogInterface.BUTTON_POSITIVE)
		}
		BigButtonsAlertDialog.Builder(requireContext())
			.setIcon(R.drawable.ic_suggestion)
			.setTitle(R.string.suggestions_enable_prompt)
			.setPositiveButton(R.string.enable, listener)
			.setNegativeButton(R.string.no_thanks, listener)
			.create()
			.show()
	}

	private fun uninstallExternalSource(source: ExternalMangaSource) {
		val uri = Uri.fromParts("package", source.packageName, null)
		val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			Intent.ACTION_DELETE
		} else {
			@Suppress("DEPRECATION")
			Intent.ACTION_UNINSTALL_PACKAGE
		}
		context?.startActivity(Intent(action, uri))
	}
}
