package org.koitharu.kotatsu.remotelist.diagnostic

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dagger.Lazy
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.R

internal fun Fragment.showSourceDiagnostic(runner: Lazy<SourceDiagnosticRunner>, sourceName: String) {
    val owner = viewLifecycleOwner
    val consent = MaterialAlertDialogBuilder(requireContext())
        .setTitle(R.string.yomea_source_diagnostic)
        .setMessage(R.string.yomea_diagnostic_intro)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.yomea_diagnostic_start) { _, _ ->
            if (isAdded) showDiagnosticReport(runner, sourceName, owner)
        }
        .create()
    consent.bindTo(owner)
    consent.show()
}

private fun Fragment.showDiagnosticReport(
    runner: Lazy<SourceDiagnosticRunner>, sourceName: String, owner: LifecycleOwner,
) {
    val context = requireContext()
    val resultView = TextView(context).apply {
        val padding = (16 * resources.displayMetrics.density).toInt()
        setPadding(padding, padding, padding, padding)
        typeface = Typeface.MONOSPACE
        textSize = 13f
        setTextIsSelectable(true)
        setText(R.string.yomea_diagnostic_running)
    }
    val scroll = ScrollView(context).apply { addView(resultView) }
    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.yomea_source_diagnostic)
        .setView(scroll)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.yomea_diagnostic_copy, null)
        .setNeutralButton(R.string.yomea_diagnostic_share, null)
        .create()
    var job: Job? = null
    dialog.bindTo(owner) { job?.cancel() }
    dialog.show()
    val copy = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    val share = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
    copy.isEnabled = false
    share.isEnabled = false
    copy.setOnClickListener {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Yomea diagnostic", resultView.text))
        if (clipboard != null) Toast.makeText(context, R.string.yomea_diagnostic_copied, Toast.LENGTH_SHORT).show()
    }
    share.setOnClickListener {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, resultView.text.toString())
        }
        try {
            startActivity(Intent.createChooser(intent, context.getString(R.string.yomea_diagnostic_share)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.yomea_diagnostic_share_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
    job = owner.lifecycleScope.launch {
        val diagnostic = withContext(Dispatchers.IO) { runner.get() }
        val report = diagnostic.run(sourceName) { progress ->
            if (dialog.isShowing) resultView.text = progress
        }
        if (dialog.isShowing) {
            resultView.text = report
            copy.isEnabled = true
            share.isEnabled = true
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText(android.R.string.ok)
        }
    }
}

/** Avoid a window leak and cancel its work when the catalogue view disappears. */
private fun AlertDialog.bindTo(owner: LifecycleOwner, onDismiss: () -> Unit = {}) {
    val observer = object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) { dismiss() }
    }
    owner.lifecycle.addObserver(observer)
    setOnDismissListener {
        owner.lifecycle.removeObserver(observer)
        onDismiss()
    }
}
