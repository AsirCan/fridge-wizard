package com.fridgewizard.app.presentation.mvi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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

    /**
     * [block]'u [viewModelScope]'ta [context] ile başlatır ve iptali güvenle
     * korur: [CancellationException] yapısal eşzamanlılık için yeniden
     * fırlatılır, diğer istisnalar [onError]'a verilir (varsayılan: yutulur).
     *
     * "launch + try/catch(CancellationException)/catch(Exception)" kalıbı
     * neredeyse her ViewModel'de tekrar ediyordu; tek yerde toplanır.
     */
    protected fun launchCatching(
        context: CoroutineContext = EmptyCoroutineContext,
        onError: (Throwable) -> Unit = {},
        block: suspend () -> Unit,
    ): Job = viewModelScope.launch(context) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            onError(error)
        }
    }
}
