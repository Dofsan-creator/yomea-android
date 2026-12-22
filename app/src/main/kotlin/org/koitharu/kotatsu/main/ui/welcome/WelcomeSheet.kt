package org.koitharu.kotatsu.main.ui.welcome

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.appcompat.app.AppCompatDelegate
import org.koitharu.kotatsu.core.prefs.AppSettings
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.core.view.updatePadding
import androidx.fragment.app.viewModels
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.model.titleResId
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.ui.widgets.ChipsView
import org.koitharu.kotatsu.core.util.ext.consume
import org.koitharu.kotatsu.core.util.ext.getDisplayName
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.tryLaunch
import org.koitharu.kotatsu.databinding.SheetWelcomeBinding
import org.koitharu.kotatsu.filter.ui.model.FilterProperty
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.scrobbling.common.domain.Scrobbler
import org.koitharu.kotatsu.sync.domain.SyncController
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class WelcomeSheet : AppCompatDialogFragment(), ChipsView.OnChipClickListener, View.OnClickListener,
	ActivityResultCallback<Uri?> {

	private val viewModel by viewModels<WelcomeViewModel>()
	private var viewBinding: SheetWelcomeBinding? = null
	private var step = 0
	private var applying = false

	@Inject
	lateinit var appSettings: AppSettings

	@Inject
	lateinit var syncController: SyncController

	@Inject
	lateinit var scrobblers: Set<@JvmSuppressWildcards Scrobbler>

	private val backupSelectCall = registerForActivityResult(
		ActivityResultContracts.OpenDocument(),
		this,
	)

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setStyle(STYLE_NO_TITLE, R.style.Theme_Yomea_Setup)
		isCancelable = false
		step = savedInstanceState?.getInt("setup_step")?.coerceIn(0, 4) ?: 0
	}

	override fun onStart() {
		super.onStart()
		dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
	}

	override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
		SheetWelcomeBinding.inflate(inflater, container, false).also { viewBinding = it }.root

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		val binding = checkNotNull(viewBinding)
		binding.chipsLocales.onChipClickListener = this
		binding.chipsType.onChipClickListener = this
		binding.chipBackup.setOnClickListener(this)
		binding.chipSync.setOnClickListener(this)
		binding.chipDirectories.setOnClickListener(this)
		binding.chipTrackerImport.setOnClickListener(this)
		// 0.2.8 (A2): the privacy policy, readable from the first screen of a new install
		binding.setupPrivacy.setOnClickListener {
			com.google.android.material.dialog.MaterialAlertDialogBuilder(it.context)
				.setTitle(R.string.yomea_privacy_policy)
				.setMessage(R.string.yomea_privacy_policy_text)
				.setPositiveButton(android.R.string.ok, null)
				.show()
		}
		binding.setupBack.setOnClickListener {
			if (!applying && step in 1..3) { step--; renderStep() }
		}
		binding.setupThemeGroup.check(when (appSettings.theme) {
			AppCompatDelegate.MODE_NIGHT_NO -> R.id.setup_theme_light
			AppCompatDelegate.MODE_NIGHT_YES -> R.id.setup_theme_dark
			else -> R.id.setup_theme_system
		})
		binding.setupThemeGroup.setOnCheckedChangeListener { _, id ->
			val mode = when (id) {
				R.id.setup_theme_light -> AppCompatDelegate.MODE_NIGHT_NO
				R.id.setup_theme_dark -> AppCompatDelegate.MODE_NIGHT_YES
				R.id.setup_theme_system -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
				else -> return@setOnCheckedChangeListener
			}
			if (appSettings.theme != mode) {
				appSettings.theme = mode
				// AppCompat recreates the host if needed; setup_step and the ViewModel survive.
				AppCompatDelegate.setDefaultNightMode(mode)
			}
		}
		binding.setupNext.setOnClickListener { next() }
		viewModel.locales.observe(viewLifecycleOwner) { onLocalesChanged(it); renderButtons() }
		viewModel.types.observe(viewLifecycleOwner) { onTypesChanged(it); renderButtons() }
		renderStep()
	}

	override fun onSaveInstanceState(outState: Bundle) {
		outState.putInt("setup_step", step)
		super.onSaveInstanceState(outState)
	}

	override fun onDestroyView() {
		viewBinding = null
		applying = false
		super.onDestroyView()
	}

	private fun next() {
		if (applying) return
		when (step) {
			0, 1, 2 -> { step++; renderStep() }
			3 -> {
				applying = true
				renderButtons()
				viewLifecycleOwner.lifecycleScope.launch {
					try {
						viewModel.applySelection()
						step = 4
						renderStep()
					} catch (e: CancellationException) {
						throw e
					} catch (e: Exception) {
						viewBinding?.root?.let { Snackbar.make(it, R.string.setup_apply_error, Snackbar.LENGTH_LONG).show() }
					} finally {
						applying = false
						renderButtons()
					}
				}
			}
			4 -> dismiss()
		}
	}

	private fun renderStep() {
		val binding = viewBinding ?: return
		listOf(binding.setupIntro, binding.setupTheme, binding.setupLanguages, binding.setupFormats, binding.setupImport).forEachIndexed { i, page ->
			page.isVisible = i == step
		}
		binding.setupStep.text = getString(R.string.setup_step, step + 1, 5)
		binding.setupProgress.progress = step + 1
		binding.scrollView.scrollTo(0, 0)
		renderButtons()
	}

	private fun renderButtons() {
		val binding = viewBinding ?: return
		binding.setupBack.isVisible = step in 1..3
		binding.setupBack.isEnabled = !applying
		binding.setupNext.setText(when {
			applying -> R.string.setup_applying
			step == 0 -> R.string.setup_start
			step == 4 -> R.string.setup_finish
			else -> R.string.setup_next
		})
		binding.setupNext.isEnabled = !applying && when (step) {
			2 -> !viewModel.locales.value.isLoading && viewModel.locales.value.selectedItems.isNotEmpty()
			3 -> !viewModel.types.value.isLoading && viewModel.types.value.selectedItems.isNotEmpty()
			else -> true
		}
	}

	override fun onChipClick(chip: Chip, data: Any?) {
		when (data) {
			is ContentType -> viewModel.setTypeChecked(data, !chip.isChecked)
			is Locale -> viewModel.setLocaleChecked(data, !chip.isChecked)
		}
	}

	override fun onClick(v: View) {
		when (v.id) {
			R.id.chip_backup -> {
				if (!backupSelectCall.tryLaunch(arrayOf("*/*"))) {
					Snackbar.make(
						v, R.string.operation_not_supported, Snackbar.LENGTH_SHORT,
					).show()
				}
			}

			R.id.chip_sync -> {
				syncController.addAccount(requireActivity()) {}
			}

            R.id.chip_directories -> {
                router.openDirectoriesSettings()
            }

            R.id.chip_tracker_import -> {
                val active = scrobblers.firstOrNull { it.isEnabled }
                if (active != null) {
                    router.openTrackerImport(active.scrobblerService)
                } else {
                    router.openAccountsSettings()
                }
            }
		}
	}

	override fun onActivityResult(result: Uri?) {
		if (result != null) {
			router.showBackupRestoreDialog(result)
		}
	}

	private fun onLocalesChanged(value: FilterProperty<Locale>) {
		val chips = viewBinding?.chipsLocales ?: return
		chips.setChips(
			value.availableItems.map {
				ChipsView.ChipModel(
					title = it.getDisplayName(chips.context),
					isChecked = it in value.selectedItems,
					data = it,
				)
			},
		)
	}

	private fun onTypesChanged(value: FilterProperty<ContentType>) {
		val chips = viewBinding?.chipsType ?: return
		chips.setChips(
			value.availableItems.map {
				ChipsView.ChipModel(
					title = getString(it.titleResId),
					isChecked = it in value.selectedItems,
					data = it,
				)
			},
		)
	}
}
