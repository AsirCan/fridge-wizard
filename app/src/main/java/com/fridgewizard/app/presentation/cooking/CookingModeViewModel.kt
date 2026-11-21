package com.fridgewizard.app.presentation.cooking

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.model.KitchenReadinessStep
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeScaler
import com.fridgewizard.app.core.model.StepDurationParser
import com.fridgewizard.app.domain.repository.CookingTimerNotifier
import com.fridgewizard.app.domain.repository.CookingTimerSession
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.usecase.MarkKitchenReadinessStepUseCase
import com.fridgewizard.app.presentation.mvi.MviViewModel
import com.fridgewizard.app.presentation.navigation.CookingModeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pişirme modunun durumu (issue #149).
 *
 * ## Tarif nereden geliyor
 *
 * Rota yalnız kimlik ve hedef porsiyon taşıyor (ROADMAP 11.5.2). Kimlik
 * **iki** kaynakta aranıyor: kayıtlı tarifler ve geçmiş. Sebep, ekranın üç
 * ayrı yerden açılabilmesi — kayıtlı tarif detayı, geçmiş detayı ve az önce
 * üretilmiş tarif. Üçüncüsünün kalıcı bir kaydı yok ama her başarılı üretim
 * zaten geçmişe yazılıyor; `RecipesViewModel` süreç ölümünden dönerken de tam
 * olarak bu yolu kullanıyor. Ayrı bir "hangi kaynaktan" parametresi taşımak
 * çağıranı, kaydetme durumunu bilmeye zorlardı — kullanıcı tarifi pişirme
 * modundayken kaydedebilir ve kaynak o anda değişirdi.
 *
 * Geçmiş kaydı en iyi çabadır ve kullanıcı geçmişi temizlemiş olabilir;
 * bulunamayan tarif bir çökme değil, ekranın "bulunamadı" hâlidir.
 *
 * ## Süreç ölümü (ADR-0014)
 *
 * Korunan iki şey var ve ikisi de kullanıcının **kaybedemeyeceği** şeyler:
 *
 * - **Bulunulan adım.** Beşinci adımdayken arka planda öldürülen bir uygulama
 *   dönüşte birinci adımı gösterirse kullanıcı tarifte yerini kaybeder.
 * - **Çalışan sayaç.** Fırındaki yemeğin sayacı sessizce ölürse zarar
 *   ekrandakinden büyüktür. Bu yüzden kalan süre değil **bitiş anı** saklanır:
 *   süreç ölü geçen süre de sayılmalı, yoksa sayaç geri döndüğünde durduğu
 *   yerden devam eder ve yemek yanar.
 *
 * Tarifin kendisi korunmaz; kimlikten yeniden okunuyor (ADR-0014 Karar 2).
 */
@HiltViewModel
class CookingModeViewModel @Inject constructor(
    private val savedRecipeRepository: SavedRecipeRepository,
    private val historyRepository: RecipeHistoryRepository,
    private val userPreferences: UserPreferencesRepository,
    private val dispatchers: DispatcherProvider,
    private val clock: EpochClock,
    private val notifier: CookingTimerNotifier,
    private val markKitchenReadinessStep: MarkKitchenReadinessStepUseCase,
    private val savedState: SavedStateHandle,
) : MviViewModel<CookingModeUiState, CookingModeAction, CookingModeEffect>(CookingModeUiState()) {

    private val route: CookingModeRoute = savedState.toRoute()

    /**
     * Kayıtlı alanlar **ilk** durum değişiminden önce okunur: [onStateChanged]
     * ilk `setState` ile birlikte koşar ve o an okunmamış bir alanın üzerine
     * varsayılanını yazardı (aynı tuzak `RecipesViewModel`'de bir kez yaşandı).
     */
    private val restoredStepIndex: Int = savedState[KEY_STEP_INDEX] ?: 0
    private val restoredDeadlineMillis: Long? = savedState[KEY_TIMER_DEADLINE]
    private val restoredTimer: CookingTimerState? = restoreTimer()

    /**
     * Tamamlanma panelinin sayısı da korunur (issue #202): panel görünürken
     * döndürme ya da süreç ölümü olursa kullanıcı "kaçıncı kez pişirdim"
     * bilgisini kaybetmemeli.
     */
    private val restoredCompletedCookCount: Int? = savedState[KEY_COMPLETED_COUNT]

    /** Çalışan sayacın bitiş anı; duraklatılmış ya da yokken `null`. */
    private var deadlineMillis: Long? = null

    private var timerJob: Job? = null

    /**
     * Bu oturumda `recordCooked` çağrıldı mı? Bayrak **çağrıdan önce**
     * yazılıyor: çift dokunma, yazma dönmeden ikinci kez basma ve konfigürasyon
     * değişimi aynı tarifi iki kez saymamalı. `SavedStateHandle`'da tutulması
     * süreç ölümünden sonra da aynı garantiyi veriyor.
     */
    private var cookRecorded: Boolean = savedState[KEY_COOK_RECORDED] ?: false

    /** Devam eden yazma; ikinci "Tamamla" bunu görüp yeni istek açmıyor. */
    private var recordCookJob: Job? = null

    init {
        deadlineMillis = if (restoredTimer?.isRunning == true) restoredDeadlineMillis else null
        setState {
            copy(
                currentStepIndex = restoredStepIndex,
                timer = restoredTimer,
                completedCookCount = restoredCompletedCookCount,
            )
        }
        // Bildirim ve alarm süreç ölümünden **kendiliğinden** sağ çıkar: ikisi
        // de sistemde durur, uygulamanın süreciyle ölmez. Burada yeniden
        // kurulsalardı aynı alarm ikinci kez planlanır ve bildirim yeniden
        // gönderilirdi (issue #164).
        if (restoredTimer?.isRunning == true) tickUntilDeadline()
        observeRecipe()
        viewModelScope.launch(dispatchers.io) {
            userPreferences.allergens
                .catch { /* DataStore okuma hatası pişirme modunu bozmaz. */ }
                .collect { allergens ->
                    setState { copy(userAllergens = allergens) }
                }
        }
        // "Pişirme Modu'nu dene" adımının gerçek kaynağı budur (issue #200):
        // ekranın kalıcı bir kaydı yok, ekranın açılmış olması kanıtın kendisi.
        // Mandal birleşimli yazar; adım zaten işaretliyse tekrar yazmak zararsız.
        viewModelScope.launch(dispatchers.io) {
            markKitchenReadinessStep(KitchenReadinessStep.COOKING_MODE)
        }
    }

    override fun onStateChanged(state: CookingModeUiState) {
        savedState[KEY_STEP_INDEX] = state.currentStepIndex
        val timer = state.timer
        savedState[KEY_TIMER_STEP] = timer?.stepIndex
        savedState[KEY_TIMER_TOTAL] = timer?.totalSeconds
        savedState[KEY_TIMER_REMAINING] = timer?.remainingSeconds
        savedState[KEY_TIMER_RUNNING] = timer?.isRunning
        savedState[KEY_TIMER_DEADLINE] = deadlineMillis
        savedState[KEY_COMPLETED_COUNT] = state.completedCookCount
    }

    override fun onAction(action: CookingModeAction) {
        when (action) {
            CookingModeAction.NextStep -> moveStep(+1)
            CookingModeAction.PreviousStep -> moveStep(-1)
            CookingModeAction.Finish -> finish()
            CookingModeAction.DismissCompleted -> sendEffect(CookingModeEffect.Finished)
            CookingModeAction.StartTimer -> startTimer()
            CookingModeAction.PauseTimer -> pauseTimer()
            CookingModeAction.DismissTimer -> dismissTimer()
        }
    }

    private data class ResolvedCookingRecipe(
        val recipe: Recipe,
        val displayTitle: String?,
        val personalNote: String?,
    )

    /**
     * Tarif iki kaynaktan birleşik olarak gözlenir; kullanıcı pişirme
     * modundayken tarifi kaydederse (ya da kaydını silerse) kaynak sessizce
     * değişir ve ekran çizilmeye devam eder.
     *
     * Kayıtlı tarifin özelleştirilmiş başlığı (`displayTitle`) ve kişisel notu
     * (`userNote`) da durumla birlikte taşınır ki ilk adımdaki alerjen taraması
     * kayıtlı tarif detayıyla aynı alanları tarasın (issue #233, ADR-0024).
     */
    private fun observeRecipe() {
        viewModelScope.launch(dispatchers.io) {
            combine(
                savedRecipeRepository.observeSavedRecipe(route.recipeId),
                historyRepository.observeHistory(),
            ) { saved, history ->
                when {
                    saved != null -> ResolvedCookingRecipe(
                        recipe = saved.recipe,
                        displayTitle = saved.displayTitle,
                        personalNote = saved.userNote?.takeIf { it.isNotBlank() },
                    )
                    else -> history.firstOrNull { it.recipe.id == route.recipeId }?.let { entry ->
                        ResolvedCookingRecipe(
                            recipe = entry.recipe,
                            displayTitle = null,
                            personalNote = null,
                        )
                    }
                }
            }.collect { found ->
                // Miktarlar hedef porsiyona ölçeklenir; süreler ve adım metni
                // değişmez (RecipeScaler). Adım kartındaki malzeme rozetleri
                // bu ölçekli listeden türediği için porsiyon değişikliği
                // rozetlere de yansır (issue #149 kabul ölçütü).
                val scaled = found?.recipe?.let { RecipeScaler.scale(it, route.servings) }
                val lastIndex = (scaled?.steps?.size ?: 0) - 1
                setState {
                    copy(
                        isLoading = false,
                        recipe = scaled,
                        displayTitle = found?.displayTitle,
                        personalNote = found?.personalNote,
                        // Tarif değişip kısaldıysa (kayıt güncellendi) imleç
                        // var olmayan bir adımda kalmasın.
                        currentStepIndex = currentStepIndex.coerceIn(0, maxOf(0, lastIndex)),
                    )
                }
            }
        }
    }

    private fun moveStep(delta: Int) {
        val state = state.value
        if (!state.hasSteps) return
        val target = (state.currentStepIndex + delta).coerceIn(0, state.stepCount - 1)
        if (target == state.currentStepIndex) return
        // Sayaç bilinçli olarak durdurulmaz: fırın çalışırken bir sonraki adımı
        // okumak olağan. Sayaç hangi adıma ait olduğunu kendisi taşıyor.
        setState { copy(currentStepIndex = target) }
    }

    /**
     * Bu adımın sayacını başlatır. Duraklatılmış **aynı adım** sayacı varsa
     * kaldığı yerden sürer; başka bir adımın sayacı varsa onun yerini alır.
     * Adımda süre yoksa hiçbir şey olmaz — düğme zaten çizilmez.
     */
    private fun startTimer() {
        val current = state.value
        val step = current.currentStep ?: return
        val existing = current.timer

        val remaining = if (existing != null &&
            existing.stepIndex == current.currentStepIndex &&
            !existing.isFinished
        ) {
            existing.remainingSeconds
        } else {
            StepDurationParser.parseSeconds(step.text) ?: return
        }
        val total = if (existing != null && existing.stepIndex == current.currentStepIndex) {
            existing.totalSeconds
        } else {
            remaining
        }

        val deadline = clock.nowMillis() + remaining * MILLIS_PER_SECOND
        deadlineMillis = deadline
        setState {
            copy(
                timer = CookingTimerState(
                    stepIndex = currentStepIndex,
                    totalSeconds = total,
                    remainingSeconds = remaining,
                    isRunning = true,
                ),
            )
        }
        notifyRunning(deadline)
        tickUntilDeadline()
    }

    private fun pauseTimer() {
        val timer = state.value.timer ?: return
        if (!timer.isRunning) return
        timerJob?.cancel()
        timerJob = null
        val remaining = remainingSeconds(timer.totalSeconds) ?: timer.remainingSeconds
        deadlineMillis = null
        setState { copy(timer = timer.copy(remainingSeconds = remaining, isRunning = false)) }
        notifier.cancel()
    }

    private fun dismissTimer() {
        timerJob?.cancel()
        timerJob = null
        deadlineMillis = null
        setState { copy(timer = null) }
        notifier.cancel()
    }

    /**
     * "Tamamla": pişirme bitti, sayaç da bitti. Ekrandan **çıkmak** sayacı
     * durdurmaz (fırın hâlâ çalışıyor olabilir) ama pişirmeyi bitirmek durdurur
     * — issue #164'teki ayrım tam olarak bu.
     *
     * Sayaç durduktan sonra tarifin pişirme sayısı artırılır (issue #202).
     * Sonuç `null` ise tarif kayıtlı değildir (geçmişten açılmış); yazma
     * başarısız olsa da kullanıcı pişirme ekranında kilitlenmez, ikisinde de
     * ekran eskisi gibi kapanır. Sayaç **bir kez** artar: bayrak yazma
     * isteğinden önce [SavedStateHandle]'a yazılıyor, çünkü çift dokunma da
     * süreç ölümünden dönüş de aynı oturumdur.
     */
    private fun finish() {
        timerJob?.cancel()
        timerJob = null
        deadlineMillis = null
        notifier.cancel()

        if (cookRecorded) {
            // Yazma hâlâ sürüyorsa beklenir; sonucu o istek getirecek. Yazma
            // hiç tamamlanmadan süreç öldüyse (uçuşan iş yok) sayaç zaten
            // harcanmıştır, ekranı kilitlememek için kapanır.
            if (recordCookJob?.isActive != true && state.value.completedCookCount == null) {
                sendEffect(CookingModeEffect.Finished)
            }
            return
        }

        cookRecorded = true
        savedState[KEY_COOK_RECORDED] = true
        recordCookJob = launchCatching(
            dispatchers.io,
            // Kalıcılık hatası kullanıcıyı ekranda bırakmaz: sayaç tutulamadı
            // diye pişirme bitmemiş sayılmaz.
            onError = { sendEffect(CookingModeEffect.Finished) },
        ) {
            val count = savedRecipeRepository.recordCooked(route.recipeId)
            if (count == null) {
                sendEffect(CookingModeEffect.Finished)
            } else {
                setState { copy(completedCookCount = count) }
            }
        }
    }

    /**
     * Bildirimi kurar. Tarif henüz yüklenmediyse sessizce atlanır: başlıksız
     * bir bildirim kullanıcıya hangi yemeğin sayacı olduğunu söylemezdi.
     */
    private fun notifyRunning(deadlineEpochMillis: Long) {
        val recipe = state.value.recipe ?: return
        notifier.start(
            CookingTimerSession(
                recipeTitle = recipe.title,
                stepNumber = state.value.currentStepIndex + 1,
                stepCount = state.value.stepCount,
                deadlineEpochMillis = deadlineEpochMillis,
            ),
        )
    }

    /**
     * Saniyede bir kalan süreyi **bitiş anından** hesaplar; tik sayarak değil.
     * Fark, kullanıcının uygulamayı arka plana aldığı (ya da sistemin tikleri
     * geciktirdiği) durumda ortaya çıkar: tik sayan bir sayaç orada geride
     * kalırdı, bitiş anından hesaplayan kalmaz.
     */
    private fun tickUntilDeadline() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch(dispatchers.main) {
            while (isActive) {
                delay(TICK_MILLIS)
                val total = state.value.timer?.totalSeconds ?: break
                val remaining = remainingSeconds(total) ?: break
                setState {
                    val timer = timer ?: return@setState this
                    copy(timer = timer.copy(remainingSeconds = remaining, isRunning = remaining > 0))
                }
                if (remaining <= 0) {
                    // Alarm **iptal edilmiyor**: uyarıyı o gönderiyor ve
                    // uygulama arka plandayken de tikleyen bu döngü onu
                    // iptal etseydi, tam ihtiyaç duyulan anda bildirim
                    // düşerdi. Çalışan bildirim kaldırmayı da alıcı yapıyor
                    // (issue #164).
                    deadlineMillis = null
                    sendEffect(CookingModeEffect.TimerFinished)
                    break
                }
            }
        }
    }

    /** Bitiş anına kalan saniye, yukarı yuvarlanmış; sayaç çalışmıyorsa `null`. */
    private fun remainingSeconds(totalSeconds: Int): Int? {
        val deadline = deadlineMillis ?: return null
        val remainingMillis = deadline - clock.nowMillis()
        return ((remainingMillis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND)
            .coerceIn(0L, totalSeconds.toLong())
            .toInt()
    }

    /**
     * Süreç ölümünden dönen sayaç. Çalışıyorken ölmüşse kalan süre **bitiş
     * anından** yeniden hesaplanır: ölü geçen zaman da sayılmalı.
     */
    private fun restoreTimer(): CookingTimerState? {
        val stepIndex: Int = savedState[KEY_TIMER_STEP] ?: return null
        val total: Int = savedState[KEY_TIMER_TOTAL] ?: return null
        val storedRemaining: Int = savedState[KEY_TIMER_REMAINING] ?: return null
        val wasRunning: Boolean = savedState[KEY_TIMER_RUNNING] ?: false

        val remaining = if (wasRunning && restoredDeadlineMillis != null) {
            ((restoredDeadlineMillis - clock.nowMillis() + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND)
                .coerceIn(0L, total.toLong())
                .toInt()
        } else {
            storedRemaining
        }

        return CookingTimerState(
            stepIndex = stepIndex,
            totalSeconds = total,
            remainingSeconds = remaining,
            // Süresi dolmuş olarak dönen sayaç "çalışıyor" sayılmaz; kullanıcı
            // bittiğini ekranda görür ve sayacı kaldırır.
            isRunning = wasRunning && remaining > 0,
        )
    }

    private companion object {
        const val KEY_STEP_INDEX = "cooking_step_index"
        const val KEY_TIMER_STEP = "cooking_timer_step"
        const val KEY_TIMER_TOTAL = "cooking_timer_total"
        const val KEY_TIMER_REMAINING = "cooking_timer_remaining"
        const val KEY_TIMER_RUNNING = "cooking_timer_running"
        const val KEY_TIMER_DEADLINE = "cooking_timer_deadline"

        /**
         * Aynı tarifin iki kez sayılmaması için oturum bayrağı; sayaç
         * yazılmadan **önce** işaretlenir (issue #202).
         */
        const val KEY_COOK_RECORDED = "cooking_cook_recorded"
        const val KEY_COMPLETED_COUNT = "cooking_completed_count"

        const val MILLIS_PER_SECOND = 1_000L

        /**
         * Tik aralığı. Saniyede bir: gösterilen en küçük birim saniye ve daha
         * sık uyanmak, ekranı zaten açık tutan bir modda pili boşuna yer.
         */
        const val TICK_MILLIS = 1_000L
    }
}
