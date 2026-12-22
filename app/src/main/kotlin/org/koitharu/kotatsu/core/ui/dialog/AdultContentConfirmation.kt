package org.koitharu.kotatsu.core.ui.dialog

import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.prefs.AppSettings

/**
 * Age confirmation before adult content is shown (0.2.8, A1): asked once, when the reader first
 * shows adult content or adds an adult source. The answer is kept; nothing else is changed.
 */
object AdultContentConfirmation {

	fun confirm(context: Context, settings: AppSettings, onConfirmed: () -> Unit) {
		if (settings.isAdultContentConfirmed) {
			onConfirmed()
			return
		}
		MaterialAlertDialogBuilder(context)
			.setTitle(R.string.adult_content_title)
			.setMessage(R.string.adult_content_message)
			.setNegativeButton(android.R.string.cancel, null)
			.setPositiveButton(R.string.adult_content_confirm) { _, _ ->
				settings.isAdultContentConfirmed = true
				onConfirmed()
			}
			.show()
	}
}

/**
 * Shown once, when the reader adds a first source (0.2.8, A7): sources are third-party sites that Yomea
 * neither runs nor checks, and official editions support the authors.
 */
object UnofficialSourceNotice {

	fun show(context: Context, settings: AppSettings, onDone: () -> Unit) {
		if (settings.isUnofficialSourceNoticeShown) {
			onDone()
			return
		}
		MaterialAlertDialogBuilder(context)
			.setTitle(R.string.unofficial_source_title)
			.setMessage(R.string.unofficial_source_message)
			.setNegativeButton(android.R.string.cancel, null)
			.setPositiveButton(R.string.unofficial_source_confirm) { _, _ ->
				settings.isUnofficialSourceNoticeShown = true
				onDone()
			}
			.show()
	}
}
