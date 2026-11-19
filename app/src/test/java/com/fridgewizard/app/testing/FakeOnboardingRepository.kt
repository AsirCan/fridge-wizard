package com.fridgewizard.app.testing

import com.fridgewizard.app.domain.repository.OnboardingRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Bellek içi tanıtım bayrağı deposu (issue #22). */
class FakeOnboardingRepository(
    initialCompleted: Boolean = false,
    /** Disk hatası senaryosu: yazma her zaman patlar. */
    private val failOnWrite: Boolean = false,
    /** Okuma hatası senaryosu: akış ilk toplamada patlar. */
    private val failOnRead: Boolean = false,
) : OnboardingRepository {

    private val _completed = MutableStateFlow(initialCompleted)

    override val hasCompletedOnboarding: Flow<Boolean> = kotlinx.coroutines.flow.flow {
        if (failOnRead) throw IOException("tanıtım bayrağı okunamadı")
        _completed.collect { emit(it) }
    }

    val isCompleted: Boolean get() = _completed.value

    override suspend fun setCompleted(completed: Boolean) {
        if (failOnWrite) throw IOException("tanıtım bayrağı yazılamadı")
        _completed.value = completed
    }

    /** Testte dışarıdan sıfırlama ("tüm verilerimi sil" akışının karşılığı). */
    fun setValue(completed: Boolean) {
        _completed.value = completed
    }
}
