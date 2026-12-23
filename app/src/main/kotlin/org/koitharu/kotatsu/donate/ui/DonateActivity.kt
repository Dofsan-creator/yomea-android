package org.koitharu.kotatsu.donate.ui

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.core.ui.BaseActivity
import org.koitharu.kotatsu.core.util.ShareHelper
import org.koitharu.kotatsu.core.util.ext.copyToClipboard
import org.koitharu.kotatsu.core.util.ext.observe
import org.koitharu.kotatsu.databinding.ActivityDonateBinding
import org.koitharu.kotatsu.donate.domain.DonationKind
import java.io.File
import java.io.IOException
import java.text.DecimalFormatSymbols

/** "Soutenir Yomea": where a voluntary donation can be sent. Nothing in the app depends on it. */
@AndroidEntryPoint
class DonateActivity : BaseActivity<ActivityDonateBinding>() {

	private val viewModel by viewModels<DonateViewModel>()

	private val saveContract = registerForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
		if (uri != null) saveImage(uri)
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(ActivityDonateBinding.inflate(layoutInflater))
		setDisplayHomeAsUp(isEnabled = true, showUpAsClose = false)
		for (kind in DonationKind.entries) {
			cardOf(kind).setOnClickListener { viewModel.select(kind) }
		}
		viewBinding.buttonCopy.setOnClickListener {
			val method = viewModel.state.value.selected ?: return@setOnClickListener
			copyToClipboard(getString(R.string.yomea_donate_title), method.address)
			message(R.string.yomea_donate_copied)
		}
		viewBinding.buttonBinance.setOnClickListener { openBinance() }
		viewBinding.imageQr.setOnClickListener { enlarge() }
		viewBinding.buttonSave.setOnClickListener {
			val method = viewModel.state.value.selected ?: return@setOnClickListener
			try {
				saveContract.launch("yomea-${method.kind.id}.jpg")
			} catch (_: ActivityNotFoundException) {
				message(R.string.yomea_donate_failed)
			}
		}
		viewBinding.buttonShare.setOnClickListener { shareImage() }
		viewModel.state.observe(this, ::bind)
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
		viewBinding.appbar.updatePadding(left = bars.left, top = bars.top, right = bars.right)
		viewBinding.scrollView.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
		return WindowInsetsCompat.CONSUMED
	}

	private fun bind(state: DonateViewModel.State) {
		val methods = state.methods ?: return
		val selected = state.selected
		for (kind in DonationKind.entries) {
			val card = cardOf(kind)
			val isSelected = kind == selected?.kind
			card.isVisible = methods.any { it.kind == kind }
			card.isChecked = isSelected
			card.setCardBackgroundColor(
				ContextCompat.getColor(this, if (isSelected) R.color.yomea_primaryContainer else R.color.yomea_surfaceContainer),
			)
			card.strokeColor = ContextCompat.getColor(this, if (isSelected) R.color.yomea_primary else R.color.yomea_rim)
		}
		viewBinding.textViewUnavailable.isVisible = selected == null
		viewBinding.panel.isVisible = selected != null
		if (selected == null) return
		val isPay = selected.kind == DonationKind.BINANCE_PAY
		viewBinding.textViewMethod.setText(
			when (selected.kind) {
				DonationKind.BINANCE_PAY -> R.string.yomea_donate_pay
				DonationKind.USDT_BEP20 -> R.string.yomea_donate_bep20
				DonationKind.USDT_TRC20 -> R.string.yomea_donate_trc20
			},
		)
		viewBinding.imageQr.setImageDrawable(state.bitmap?.rounded())
		viewBinding.imageQr.contentDescription = getString(R.string.yomea_donate_qr_enlarge, viewBinding.textViewMethod.text)
		viewBinding.imageQr.isVisible = state.bitmap != null
		viewBinding.textViewScan.isVisible = state.bitmap != null
		viewBinding.groupImage.isVisible = state.bitmap != null
		viewBinding.textViewScan.setText(if (isPay) R.string.yomea_donate_scan_binance else R.string.yomea_donate_scan_wallet)
		viewBinding.textViewAddressLabel.setText(if (isPay) R.string.yomea_donate_id else R.string.yomea_donate_address)
		viewBinding.textViewAddress.text = selected.address
		viewBinding.textViewNetwork.setTextOrHide(
			selected.kind.network?.let { getString(R.string.yomea_donate_network, it) },
		)
		viewBinding.textViewMinimum.setTextOrHide(
			selected.minimum?.let { getString(R.string.yomea_donate_minimum, it.replace('.', DecimalFormatSymbols.getInstance().decimalSeparator)) },
		)
		viewBinding.textViewWarning.setTextOrHide(
			selected.kind.network?.let { getString(R.string.yomea_donate_warning, it) },
		)
		viewBinding.buttonCopy.setText(if (isPay) R.string.yomea_donate_copy_id else R.string.yomea_donate_copy_address)
		viewBinding.buttonBinance.isVisible = isPay
	}

	/** The pictures of Binance are cards with round corners, black behind them. Saved and shared as they are. */
	private fun Bitmap.rounded() = RoundedBitmapDrawableFactory.create(resources, this).also {
		it.cornerRadius = width * 0.05f
	}

	private fun TextView.setTextOrHide(value: String?) {
		text = value
		isVisible = value != null
	}

	private fun cardOf(kind: DonationKind): MaterialCardView = when (kind) {
		DonationKind.BINANCE_PAY -> viewBinding.cardPay
		DonationKind.USDT_BEP20 -> viewBinding.cardBep20
		DonationKind.USDT_TRC20 -> viewBinding.cardTrc20
	}

	private fun enlarge() {
		val bitmap = viewModel.state.value.bitmap ?: return
		val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
		val view = ImageView(this)
		view.setBackgroundColor(Color.WHITE)
		view.scaleType = ImageView.ScaleType.FIT_CENTER
		view.setImageDrawable(bitmap.rounded())
		view.contentDescription = getString(R.string.yomea_donate_qr_close)
		view.setOnClickListener { dialog.dismiss() }
		dialog.setContentView(view)
		dialog.show()
	}

	private fun openBinance() {
		for (address in arrayOf("bnc://app.binance.com/", "https://www.binance.com/")) {
			try {
				startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
				return
			} catch (_: ActivityNotFoundException) {
				// Binance is not installed: its site, then
			}
		}
		message(R.string.yomea_donate_failed)
	}

	private fun saveImage(uri: Uri) {
		val image = viewModel.state.value.image
		if (image == null) {
			message(R.string.yomea_donate_failed)
			return
		}
		lifecycleScope.launch {
			val isSaved = withContext(Dispatchers.IO) {
				try {
					contentResolver.openOutputStream(uri)?.use { it.write(image) } != null
				} catch (_: IOException) {
					false
				}
			}
			message(if (isSaved) R.string.yomea_donate_saved else R.string.yomea_donate_failed)
		}
	}

	private fun shareImage() {
		val state = viewModel.state.value
		val image = state.image ?: return
		val name = "yomea-${state.selected?.kind?.id}.jpg"
		lifecycleScope.launch {
			val file = withContext(Dispatchers.IO) {
				try {
					File(cacheDir, "donations").apply { mkdirs() }.resolve(name).apply { writeBytes(image) }
				} catch (_: IOException) {
					null
				}
			}
			if (file == null) {
				message(R.string.yomea_donate_failed)
			} else {
				ShareHelper(this@DonateActivity).shareImage(
					FileProvider.getUriForFile(this@DonateActivity, "${BuildConfig.APPLICATION_ID}.files", file),
				)
			}
		}
	}

	private fun message(text: Int) = Snackbar.make(viewBinding.root, text, Snackbar.LENGTH_SHORT).show()
}
