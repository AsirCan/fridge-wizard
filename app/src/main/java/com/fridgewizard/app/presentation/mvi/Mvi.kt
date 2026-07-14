package com.fridgewizard.app.presentation.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Ekranın tek ve değişmez durum modeli (ROADMAP 5 / 8.2.2). */
interface UiState

/** Kullanıcı veya sistem olayları. */
interface UiAction

/** Navigasyon, snackbar gibi tek seferlik etkiler. */
interface UiEffect

/**
 * MVI ViewModel temeli: [state] tek yönlü akışla güncellenir,
 * [effects] her etkiyi tam olarak bir kez teslim eder.
 */
abstract class MviViewModel<S : UiState, A : UiAction, E : UiEffect>(
    initialState: S,
) : ViewModel() {

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<S> = _state.asStateFlow()

    private val _effects = Channel<E>(Channel.BUFFERED)
    val effects: Flow<E> = _effects.receiveAsFlow()

    abstract fun onAction(action: A)

    protected fun setState(reducer: S.() -> S) {
        _state.value = _state.value.reducer()
    }

    protected fun sendEffect(effect: E) {
        viewModelScope.launch { _effects.send(effect) }
    }
}
