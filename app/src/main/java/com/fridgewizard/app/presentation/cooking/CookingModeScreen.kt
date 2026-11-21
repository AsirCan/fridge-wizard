package com.fridgewizard.app.presentation.cooking

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Recipe
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.app.core.model.RecipeStepIngredients
import com.fridgewizard.app.core.model.StepDurationParser
import com.fridgewizard.app.presentation.common.KeepScreenOn
import com.fridgewizard.app.presentation.common.RecipeAllergenScanner
import com.fridgewizard.app.presentation.common.formatQuantity
import com.fridgewizard.app.presentation.common.toLabelRes
import java.util.Locale

/**
 * Pişirme modu (issue #149): tarif okunacak bir belge değil, **uygulanacak**
 * bir sıra hâline gelir.
 *
 * Ekran açıkken ekran zaman aşımı devre dışıdır ([KeepScreenOn]); mutfakta
 * telefon tezgahtadır ve kullanıcının elleri doludur.
 */
@Composable
fun CookingModeScreen(
    onNavigateBack: () -> Unit,
    viewModel: CookingModeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val timerFinishedMessage = stringResource(R.string.cooking_timer_finished_snackbar)
    val requestNotificationPermission = rememberNotificationPermissionRequest()

    // Bayrak **durumsuz gövdede değil burada**: gövdeyi görsel, erişilebilirlik
    // ve adaptif kapıları da çiziyor ve orada pencere/yaşam döngüsü sahibi
    // üretimdeki gibi değil. Ekranı açık tutmak bir yan etki, bir düzen kararı
    // değil; kendi testi `KeepScreenOnTest`.
    KeepScreenOn()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                CookingModeEffect.Finished -> onNavigateBack()
                CookingModeEffect.TimerFinished -> snackbarHostState.showSnackbar(timerFinishedMessage)
            }
        }
    }

    CookingModeContent(
        state = state,
        onAction = { action ->
            // Bildirim izni **sayaç kurulurken** isteniyor, ekran açılırken
            // değil: kullanıcı istemi ilk kez orada anlamlandırabiliyor
            // (issue #164). Sonuç beklenmiyor — izin verilirse sonraki
            // `start` çağrısı bildirimi gösterir, verilmezse uygulama içi
            // sayaç aynen çalışmaya devam eder.
            if (action == CookingModeAction.StartTimer) requestNotificationPermission()
            viewModel.onAction(action)
        },
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
    )
}

/**
 * `POST_NOTIFICATIONS` istemi (API 33+). Altındaki sürümlerde bildirimler
 * izinsiz gösterilir ve dönen lambda hiçbir şey yapmaz.
 *
 * İstem **en fazla bir kez** açılır: sistem zaten kalıcı reddi ikinci çağrıda
 * sessizce yutuyor, ama her sayaç başlatışında yeniden denemek kullanıcının
 * kararına saygısızlık olurdu.
 */
@Composable
private fun rememberNotificationPermissionRequest(): () -> Unit {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return remember { {} }

    val context = LocalContext.current
    var requested by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Sonuç ekranı değiştirmiyor: bildirim yoksa sayaç yalnız uygulama içinde çalışır. */ }

    return {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted && !requested) {
            requested = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/**
 * Ekranın durumsuz gövdesi (issue #14 kapısının çizdiği şey).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CookingModeContent(
    state: CookingModeUiState,
    onAction: (CookingModeAction) -> Unit,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.recipe?.title ?: stringResource(R.string.title_cooking_mode),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cooking_close_content_desc),
                        )
                    }
                },
            )
        },
        bottomBar = {
            // Tamamlanma paneli görünürken adım gezintisi çizilmez: pişirme
            // bitmiştir ve ekranda tek bir birincil eylem kalmalı (issue #202).
            if (state.hasSteps && state.completedCookCount == null) {
                CookingStepBar(state = state, onAction = onAction)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(
                    modifier = Modifier.testTag("loading_indicator"),
                )

                else -> {
                    val completedCount = state.completedCookCount
                    if (completedCount != null) {
                        CookingCompletedPanel(count = completedCount, onAction = onAction)
                    } else if (state.recipe == null) {
                        Text(
                            text = stringResource(R.string.saved_recipe_not_found),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.testTag("cooking_recipe_not_found"),
                        )
                    } else if (!state.hasSteps) {
                        Text(
                            text = stringResource(R.string.cooking_no_steps),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.testTag("cooking_no_steps"),
                        )
                    } else {
                        CookingStepBody(state = state, onAction = onAction)
                    }
                }
            }
        }
    }
}

/**
 * "Tamamla" sonrası tamamlanma paneli (issue #202): kullanıcı kaçıncı kez
 * pişirdiğini görür ve tek bir düğmeyle çıkar. Adım metni ve sayaç panelin
 * arkasında kalmaz; panel gövdenin tek çocuğu.
 *
 * Metin `heading` semantiğiyle işaretli: TalkBack paneli başlık olarak duyurur
 * ve kullanıcı ekranın değiştiğini anlar. Düğme 48dp altına inmez.
 */
@Composable
private fun CookingCompletedPanel(
    count: Int,
    onAction: (CookingModeAction) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cooking_completed_panel"),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                text = stringResource(R.string.cooking_completed_count, count),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Button(
                onClick = { onAction(CookingModeAction.DismissCompleted) },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("cooking_completed_close"),
            ) {
                Text(text = stringResource(R.string.cooking_completed_close))
            }
        }
    }
}

@Composable
private fun CookingStepBody(
    state: CookingModeUiState,
    onAction: (CookingModeAction) -> Unit,
) {
    val recipe = state.recipe ?: return
    val step = state.currentStep ?: return

    StepProgress(current = state.currentStepIndex + 1, total = state.stepCount)

    // İlk adımda tarifin alerjen uyarıları ve eşleşmeyen alerjen hatırlatması
    // adım kartının üstünde gösterilir (issue #233, ADR-0024): kullanıcı
    // pişirmeye başlamadan hemen önce uyarıyı görür; sonraki adımlarda
    // adım metni aşağı itilmez.
    if (state.isFirstStep) {
        CookingAllergenBanner(
            recipe = recipe,
            userAllergens = state.userAllergens,
            displayTitle = state.displayTitle ?: recipe.title,
            personalNote = state.personalNote,
        )
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Mutfak tipografisi: kullanıcı telefona bir kol boyu uzaktan
            // bakıyor; `bodyMedium`'in iki katı punto bu mesafe için seçildi.
            //
            // Bu bir **tasarım** kararı, kapı kararı değil: `displayMedium` ile
            // denendi ve erişilebilirlik kapısı yeşil kaldı (ölçüldü, TEST_LOG
            // 6 Eylül 2026). Yani üst sınırı kapı çizmiyor — kart, %200 yazı
            // ölçeğinde adım metninden başka bir şey göstermez hâle geldiği
            // için burada duruldu. Büyütülecekse kapıya güvenilemez, göze
            // bakılır.
            Text(
                text = step.text,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag("cooking_step_text"),
            )

            val stepIngredients = RecipeStepIngredients.forStep(recipe, step)
            if (stepIngredients.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cooking_step_ingredients_header),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("cooking_step_ingredients"),
                ) {
                    stepIngredients.forEach { ingredient ->
                        StepIngredientChip(ingredient)
                    }
                }
            }
        }
    }

    CookingTimerCard(
        timer = state.timer?.takeIf { it.stepIndex == state.currentStepIndex },
        stepSeconds = StepDurationParser.parseSeconds(step.text),
        onAction = onAction,
    )
}

/**
 * Pişirme modunun ilk adımında tarifin alerjen uyarılarını ve eşleşmeyen
 * kullanıcı alerjenleri için manuel kontrol hatırlatmasını gösterir
 * (issue #233, ADR-0024).
 */
@Composable
private fun CookingAllergenBanner(
    recipe: Recipe,
    userAllergens: List<String>,
    displayTitle: String = recipe.title,
    personalNote: String? = null,
) {
    val locales = LocalConfiguration.current.locales
    val warningLanguage = (if (!locales.isEmpty) locales[0]?.language else null)
        ?.takeIf { it.isNotBlank() }
        ?: recipe.language.code
    val evaluation = remember(recipe, displayTitle, personalNote, userAllergens, warningLanguage) {
        RecipeAllergenScanner.evaluate(
            recipe = recipe,
            userAllergens = userAllergens,
            language = warningLanguage,
            displayTitle = displayTitle,
            personalNote = personalNote,
        )
    }
    if (evaluation.warnings.isEmpty() && evaluation.unmatchedAllergens.isEmpty()) return

    if (evaluation.warnings.isNotEmpty()) {
        // `mergeDescendants = true` ile kart tek erişilebilirlik durağında
        // yalnızca bir kez okunur (mükerrer contentDescription verilmez).
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .testTag("cooking_allergen_section"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.recipe_allergen_header),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.semantics { heading() },
                )
                evaluation.warnings.forEach { warning ->
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }

    if (evaluation.unmatchedAllergens.isNotEmpty()) {
        val reminderText = stringResource(
            R.string.recipe_allergen_check_reminder,
            evaluation.unmatchedAllergens.joinToString(", "),
        )
        val isOnlyBanner = evaluation.warnings.isEmpty()
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .testTag(if (isOnlyBanner) "cooking_allergen_section" else "cooking_allergen_reminder"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.recipe_allergen_reminder_header),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Text(
                    text = reminderText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** "Adım 2 / 5" + doluluk çubuğu. */
@Composable
private fun StepProgress(current: Int, total: Int) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.cooking_step_counter, current, total),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("cooking_step_counter"),
        )
        LinearProgressIndicator(
            progress = { if (total > 0) current.toFloat() / total else 0f },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Adımda geçen malzeme ve **ölçeklenmiş** miktarı. Rozet tıklanabilir değil:
 * bilgi taşır, eylem değil — TalkBack'te düğme gibi duyurulması yanıltıcı
 * olurdu.
 */
@Composable
private fun StepIngredientChip(ingredient: RecipeIngredient) {
    val quantity = ingredient.quantity?.let { value ->
        val unit = ingredient.unit?.let { " " + stringResource(it.toLabelRes()) }.orEmpty()
        " — ${formatQuantity(value)}$unit"
    }.orEmpty()
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = "${ingredient.name}$quantity",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/**
 * Adımın süresi için geri sayım. Adımda süre yoksa **ve** kurulmuş bir sayaç
 * da yoksa hiç çizilmez: her adımda duran boş bir sayaç kartı, asıl içeriği
 * (adım metnini) aşağı iter.
 */
@Composable
private fun CookingTimerCard(
    timer: CookingTimerState?,
    stepSeconds: Int?,
    onAction: (CookingModeAction) -> Unit,
) {
    if (timer == null && stepSeconds == null) return

    val finished = timer != null && timer.isFinished
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (finished) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cooking_timer_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(
                    if (finished) R.string.cooking_timer_finished else R.string.cooking_timer_remaining,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatRemaining(timer?.remainingSeconds ?: stepSeconds ?: 0),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.testTag("cooking_timer_remaining"),
            )
            // %200 yazı ölçeğinde ve dar ekranlarda düğmelerin ezilmemesi için
            // `Row` yerine `FlowRow` kullanılır.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (timer != null && timer.isRunning) {
                    OutlinedButton(
                        onClick = { onAction(CookingModeAction.PauseTimer) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cooking_timer_pause"),
                    ) {
                        Text(text = stringResource(R.string.cooking_timer_pause_button))
                    }
                } else {
                    Button(
                        onClick = { onAction(CookingModeAction.StartTimer) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cooking_timer_start"),
                    ) {
                        Text(
                            text = stringResource(
                                if (timer != null && !timer.isFinished) {
                                    R.string.cooking_timer_resume_button
                                } else {
                                    R.string.cooking_timer_start_button
                                },
                            ),
                        )
                    }
                }
                if (timer != null) {
                    TextButton(
                        onClick = { onAction(CookingModeAction.DismissTimer) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cooking_timer_dismiss"),
                    ) {
                        Text(text = stringResource(R.string.cooking_timer_dismiss_button))
                    }
                }
            }
        }
    }
}

/**
 * Adım gezintisi ekranın **altında** ve kaydırmanın dışında: kullanıcı uzun
 * bir adımın sonuna inmeden de bir sonrakine geçebilmeli, üstelik başparmağın
 * ulaştığı yerden.
 */
@Composable
private fun CookingStepBar(
    state: CookingModeUiState,
    onAction: (CookingModeAction) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = { onAction(CookingModeAction.PreviousStep) },
                enabled = !state.isFirstStep,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("cooking_previous_button"),
            ) {
                Text(text = stringResource(R.string.cooking_previous_button))
            }
            if (state.isLastStep) {
                Button(
                    onClick = { onAction(CookingModeAction.Finish) },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("cooking_finish_button"),
                ) {
                    Text(text = stringResource(R.string.cooking_finish_button))
                }
            } else {
                Button(
                    onClick = { onAction(CookingModeAction.NextStep) },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("cooking_next_button"),
                ) {
                    Text(text = stringResource(R.string.cooking_next_button))
                }
            }
        }
    }
}

/**
 * Saniyeyi `s:ss` / `d:ss:ss` biçimine çevirir. Rakamlar cihazın yereliyle
 * biçimlenir; sıfır dolgusu olmadan "5:0" okunur bir sayaç değil.
 */
internal fun formatRemaining(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val seconds = safe % 60
    val locale = Locale.getDefault()
    return if (hours > 0) {
        String.format(locale, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(locale, "%d:%02d", minutes, seconds)
    }
}
