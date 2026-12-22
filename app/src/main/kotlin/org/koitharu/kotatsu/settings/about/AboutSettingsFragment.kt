package org.koitharu.kotatsu.settings.about

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import androidx.fragment.app.viewModels
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.combine
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.github.AppVersion
import org.koitharu.kotatsu.core.nav.router
import org.koitharu.kotatsu.core.prefs.AppSettings
import org.koitharu.kotatsu.core.ui.BasePreferenceFragment
import org.koitharu.kotatsu.core.util.ext.getDisplayMessage
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.core.util.ext.observeEvent

@AndroidEntryPoint
class AboutSettingsFragment : BasePreferenceFragment(R.string.about) {

	private val viewModel by viewModels<AboutSettingsViewModel>()

	override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
		addPreferencesFromResource(R.xml.pref_about)
		findPreference<Preference>(AppSettings.KEY_APP_VERSION)?.run {
			title = getString(R.string.yomea_about_version, BuildConfig.VERSION_NAME)
		}

	}

	override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
		super.onViewCreated(view, savedInstanceState)
		combine(viewModel.isUpdateSupported, viewModel.isLoading, ::Pair)
			.observe(viewLifecycleOwner) { (isUpdateSupported, isLoading) ->
				findPreference<SwitchPreferenceCompat>(AppSettings.KEY_APP_UPDATE_NOTIFICATIONS)?.isVisible = isUpdateSupported
				findPreference<Preference>(AppSettings.KEY_APP_VERSION)?.isEnabled = isUpdateSupported && !isLoading
				findPreference<Preference>(KEY_PARSERS_VERSION)?.isEnabled = !isLoading
			}
		viewModel.onUpdateAvailable.observeEvent(viewLifecycleOwner, ::onUpdateAvailable)
		viewModel.onError.observeEvent(viewLifecycleOwner) { Snackbar.make(listView, it.getDisplayMessage(resources), Snackbar.LENGTH_LONG).show() }
		viewModel.parsers.observe(viewLifecycleOwner, ::onParsersChanged)
		viewModel.onParsersChecked.observeEvent(viewLifecycleOwner, ::onParsersChecked)
	}

	override fun onPreferenceTreeClick(preference: Preference): Boolean {
		return when (preference.key) {
			AppSettings.KEY_APP_VERSION -> {
				viewModel.checkForUpdates()
				true
			}

			AppSettings.KEY_LINK_GITHUB -> openLink(PROJECT_URL, preference.title)
			AppSettings.KEY_LINK_MANUAL -> openLink("$PROJECT_URL#readme", preference.title)
			"yomea_about_parsers" -> openLink("https://github.com/Dofsan-creator/yomea-parsers", preference.title)
			"yomea_about_issues" -> openLink("$PROJECT_URL/issues", preference.title)
			"yomea_about_license" -> openLink("$PROJECT_URL/blob/v0.1.7/LICENSE", preference.title)
			"yomea_about_credits" -> openLink("$PROJECT_URL/blob/v0.1.7/README-UPSTREAM.md", preference.title)
			"yomea_about_privacy" -> {
				// In the app itself: readable offline, and always the policy of this version
				com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
					.setTitle(R.string.yomea_privacy_policy)
					.setMessage(R.string.yomea_privacy_policy_text)
					.setPositiveButton(android.R.string.ok, null)
					.show()
				true
			}

			"yomea_about_takedown" -> {
				// 0.2.8 (A5): how a rights holder asks for a source to be removed, and where
				com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
					.setTitle(R.string.yomea_takedown)
					.setMessage(R.string.yomea_takedown_text)
					.setNegativeButton(android.R.string.cancel, null)
					.setPositiveButton(R.string.yomea_takedown_contact) { _, _ ->
						openLink("$PROJECT_URL/issues", preference.title)
					}
					.show()
				true
			}

			KEY_PARSERS_VERSION -> {
				if (viewModel.isParsersUpdateSupported) {
					viewModel.checkParsers()
				} else {
					Snackbar.make(listView, R.string.yomea_parser_updates_unconfigured, Snackbar.LENGTH_LONG).show()
				}
				true
			}

			else -> super.onPreferenceTreeClick(preference)
		}
	}

	private fun onUpdateAvailable(version: AppVersion?) {
		if (version == null) {
			Snackbar.make(listView, R.string.no_update_available, Snackbar.LENGTH_SHORT).show()
		} else {
			startActivity(Intent(requireContext(), AppUpdateActivity::class.java))
		}
	}

	private fun onParsersChanged(info: AboutSettingsViewModel.ParsersInfo?) {
		val preference = findPreference<Preference>(KEY_PARSERS_VERSION) ?: return
		if (info == null) {
			preference.summary = null
			return
		}
		val version = if (info.timestamp > 0L) {
			val date = DateUtils.formatDateTime(
				preference.context,
				info.timestamp,
				DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH,
			)
			"$date (${info.revision})"
		} else {
			info.revision
		}
		preference.summary = getString(
			if (info.isBuiltIn) R.string.sources_version_built_in else R.string.sources_version_downloaded,
			version,
		)
	}

	private fun onParsersChecked(result: Result<Boolean>) {
		val message = result.fold(
			onSuccess = { getString(if (it) R.string.sources_updated else R.string.sources_up_to_date) },
			onFailure = { it.getDisplayMessage(resources) },
		)
		Snackbar.make(listView, message, Snackbar.LENGTH_SHORT).show()
	}

	private fun openLink(
		url: String,
		title: CharSequence?
	): Boolean = if (router.openExternalBrowser(url, title)) {
		true
	} else {
		Snackbar.make(listView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT).show()
		false
	}

	private companion object {
		const val KEY_PARSERS_VERSION = "parsers_version"
		const val PROJECT_URL = "https://github.com/Dofsan-creator/yomea-android"
	}
}
