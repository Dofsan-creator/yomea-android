package org.koitharu.kotatsu.donate.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koitharu.kotatsu.core.ui.BaseViewModel
import org.koitharu.kotatsu.donate.domain.DonationKind
import org.koitharu.kotatsu.donate.domain.DonationMethod
import org.koitharu.kotatsu.donate.domain.DonationRepository
import javax.inject.Inject

@HiltViewModel
class DonateViewModel @Inject constructor(
	private val savedStateHandle: SavedStateHandle,
	private val repository: DonationRepository,
) : BaseViewModel() {

	/** @property methods `null` until they are read */
	class State(
		val methods: List<DonationMethod>? = null,
		val selected: DonationMethod? = null,
		val image: ByteArray? = null,
		val bitmap: Bitmap? = null,
	)

	private val _state = MutableStateFlow(State())
	val state: StateFlow<State> = _state.asStateFlow()

	init {
		launchJob(Dispatchers.Default) {
			show()
			if (repository.refresh()) show()
		}
	}

	fun select(kind: DonationKind) {
		savedStateHandle[KEY_KIND] = kind.id
		launchJob(Dispatchers.Default) { show() }
	}

	private suspend fun show() {
		val methods = repository.getMethods()
		val id = savedStateHandle.get<String>(KEY_KIND)
		val selected = methods.find { it.kind.id == id } ?: methods.firstOrNull()
		val image = selected?.let { repository.getImage(it) }
		val bitmap = image?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
		// Another method may have been chosen while this one was read: its picture must not come with that address
		if (savedStateHandle.get<String>(KEY_KIND) == id) {
			_state.value = State(methods, selected, image.takeIf { bitmap != null }, bitmap)
		}
	}

	private companion object {
		const val KEY_KIND = "kind"
	}
}
