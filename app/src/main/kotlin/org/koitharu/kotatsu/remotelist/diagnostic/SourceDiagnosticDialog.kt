package org.koitharu.kotatsu.remotelist.diagnostic

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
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
    val scroll = ReportScrollView(context).apply { addView(resultView) }
    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.yomea_source_diagnostic)
        .setView(scroll)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(R.string.yomea_diagnostic_copy, null)
        .setNeutralButton(R.string.yomea_diagnostic_report, null)
        .create()
    var job: Job? = null
    dialog.bindTo(owner) { job?.cancel() }
    dialog.show()
    val copy = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    val share = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
    copy.isEnabled = false
    share.isEnabled = false
    copy.setOnClickListener {
        if (context.copyDiagnostic(resultView.text)) {
            Toast.makeText(context, R.string.yomea_diagnostic_copied, Toast.LENGTH_SHORT).show()
        }
    }
    share.setOnClickListener {
        // Copied first: GitHub's own app, or a sign-in on the way, may lose what the form was filled with.
        context.copyDiagnostic(resultView.text)
        val url = diagnosticIssueUrl(resultView.text.toString()).toString()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.yomea_diagnostic_report_unavailable, Toast.LENGTH_SHORT).show()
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

/** Leaves the room the three buttons need under a long report: a dialog clips them otherwise. */
private class ReportScrollView(context: Context) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val limit = (resources.displayMetrics.heightPixels * 0.45f).toInt()
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) limit
        else minOf(limit, MeasureSpec.getSize(heightMeasureSpec))
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST))
    }
}

private fun Context.copyDiagnostic(text: CharSequence): Boolean {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    clipboard.setPrimaryClip(ClipData.newPlainText("Yomea diagnostic", text))
    return true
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
