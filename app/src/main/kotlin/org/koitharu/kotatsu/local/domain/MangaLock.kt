package org.koitharu.kotatsu.local.domain

import org.koitharu.kotatsu.core.util.MultiMutex
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MangaLock @Inject constructor() : MultiMutex<Long>()
