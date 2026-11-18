package com.fridgewizard.app.presentation.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.account.GoogleSignInButton
import com.fridgewizard.app.presentation.adaptive.AdaptiveLayout
import com.fridgewizard.app.presentation.common.KitchenDefaultsOptions
import com.fridgewizard.app.presentation.common.kitchenDefaultMaxTimeLabel
import com.fridgewizard.app.presentation.common.kitchenDefaultMaxTimeTagSuffix
import com.fridgewizard.app.presentation.common.kitchenDefaultServingsLabel
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * İlk açılış tanıtımı (issue #22, #199, ROADMAP §12a F7): değer önerisi,
 * yapay zekâ doğrulama beklentisi, gizlilik özeti ve akıllı varsayılanlar.
 *
 * Ekran iki parçadır: burada yalnız ViewModel bağlantısı vardır, sayfaların
 * kendisi durumsuz [OnboardingPages] içindedir — cihaz ve birim testleri
 * sayfaları DataStore bayrağından bağımsız render edebilsin diye.
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    /**
     * Kullanıcı son sayfadan giriş yapmayı seçti: tanıtım kapanır ve hesap
     * ekranı açılır (issue #103). Tanıtım giriş akışını kendisi yürütmez.
     */
    onFinishedToAccount: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                OnboardingEffect.Completed -> onFinished()
                OnboardingEffect.CompletedWithSignIn -> onFinishedToAccount()
            }
        }
    }

    OnboardingPages(
        state = state,
        onAction = viewModel::onAction,
    )
}

/**
 * Tanıtımın durumsuz gövdesi. Sayfa konumu `rememberPagerState` içinde
 * `rememberSaveable` ile tutulur; ekran döndürmede ve süreç ölümünde korunur.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingPages(
    state: OnboardingUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
) {
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { TOTAL_PAGES },
    )
    val coroutineScope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == TOTAL_PAGES - 1

    // Kiler adları aktif uygulama diliyle (stringResource) burada çözülür:
    // ViewModel Context'e bağlanmaz ve uygulama içi dil değişimi doğru yansır.
    val selectedStapleNames = PantryStaple.entries
        .filter { it in state.selectedStaples }
        .map { stringResource(it.labelRes) }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        // Geniş ekranda (tablet/katlanabilir) tek sütunu okunabilir genişlikte
        // tutup yatayda ortalar (AdaptiveContentPane ile aynı eşik, issue #26).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = AdaptiveLayout.MAX_CONTENT_WIDTH)
                    .fillMaxSize(),
            ) {
                // Atla son sayfa dahil tüm sayfalarda görünür ve mevcut
                // seçimleri (dokunulmadıysa varsayılanları) yazar.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    TextButton(
                        onClick = { onAction(OnboardingAction.Skip(selectedStapleNames)) },
                        enabled = !state.isCompleting,
                        modifier = Modifier.testTag("onboarding_skip_button"),
                    ) {
                        Text(text = stringResource(R.string.onboarding_skip))
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("onboarding_pager"),
                ) { pageIndex ->
                    if (pageIndex < introPages.size) {
                        OnboardingPageContent(page = introPages[pageIndex], pageIndex = pageIndex)
                    } else {
                        OnboardingDefaultsPage(
                            state = state,
                            onAction = onAction,
                            modifier = Modifier.testTag("onboarding_page_$pageIndex"),
                        )
                    }
                }

                PageIndicator(
                    currentPage = pagerState.currentPage,
                    pageCount = TOTAL_PAGES,
                )

                // Giriş teklifi yalnız son sayfada ve birincil devam düğmesinin
                // üstünde: ADR-0021 Karar 1 gereği giriş isteğe bağlıdır.
                if (isLastPage && state.isSignInAvailable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GoogleSignInButton(
                            onClick = {
                                onAction(OnboardingAction.FinishWithSignIn(selectedStapleNames))
                            },
                            enabled = !state.isCompleting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_sign_in_button"),
                        )
                        Text(
                            text = stringResource(R.string.onboarding_sign_in_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .testTag("onboarding_sign_in_note"),
                        )
                    }
                }

                if (isLastPage) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onAction(OnboardingAction.Finish(selectedStapleNames)) },
                            enabled = !state.isCompleting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_continue_defaults_button"),
                        ) {
                            Text(text = stringResource(R.string.onboarding_continue_defaults))
                        }
                        // %200 yazı ölçeğinde dar ekranda iki düğme yan yana
                        // sıkışmasın diye Row yerine FlowRow kullanılır.
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                },
                                modifier = Modifier.testTag("onboarding_back_button"),
                            ) {
                                Text(text = stringResource(R.string.onboarding_back))
                            }
                            TextButton(
                                onClick = { onAction(OnboardingAction.ChooseMyself) },
                                enabled = !state.isCompleting,
                                modifier = Modifier.testTag("onboarding_choose_myself_button"),
                            ) {
                                Text(text = stringResource(R.string.onboarding_choose_myself))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (pagerState.currentPage > 0) {
                            TextButton(
                                onClick = {
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                },
                                modifier = Modifier.testTag("onboarding_back_button"),
                            ) {
                                Text(text = stringResource(R.string.onboarding_back))
                            }
                        }
                        Box(modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            },
                            modifier = Modifier.testTag("onboarding_next_button"),
                        ) {
                            Text(text = stringResource(R.string.onboarding_next))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPageContent(page: OnboardingPage, pageIndex: Int) {
    Column(
        // Büyük yazı tipinde içerik taşarsa kaydırılabilir; sığdığında ortalanır.
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 16.dp)
            .testTag("onboarding_page_$pageIndex"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(page.emojiRes),
            fontSize = 56.sp,
            // Dekoratif: başlık ve gövde aynı şeyi zaten anlatıyor, TalkBack
            // emoji adını ayrıca okumasın.
            modifier = Modifier.clearAndSetSemantics { },
        )
        Text(
            text = stringResource(page.titleRes),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            text = stringResource(page.bodyRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp),
        )
        page.highlightRes?.let { highlightRes ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(top = 20.dp),
            ) {
                Text(
                    text = stringResource(highlightRes),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/**
 * Tanıtımın 4. sayfası: akıllı varsayılanlar (issue #199).
 *
 * Üç seçim (porsiyon, evdeki temel malzemeler, azami süre) önceden seçili
 * gelir; kullanıcı dokunarak değiştirir veya doğrudan onaylar. %200 yazı
 * ölçeğinde ve kısa yatay pencerede kesilmemesi için dikey kaydırılabilir.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingDefaultsPage(
    state: OnboardingUiState,
    onAction: (OnboardingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_page4_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.onboarding_page4_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading(text = stringResource(R.string.onboarding_defaults_servings_header))
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                KitchenDefaultsOptions.SERVINGS.forEachIndexed { index, servingsOption ->
                    SegmentedButton(
                        selected = state.servings == servingsOption,
                        onClick = { onAction(OnboardingAction.SelectServings(servingsOption)) },
                        enabled = !state.isCompleting,
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = KitchenDefaultsOptions.SERVINGS.size,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_servings_$servingsOption"),
                    ) {
                        // Etiket çözümü Ayarlar ile ortak: çeviri tek yerde kalır.
                        Text(text = kitchenDefaultServingsLabel(servingsOption))
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading(text = stringResource(R.string.onboarding_defaults_pantry_header))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PantryStaple.entries.forEach { staple ->
                    // Ek contentDescription yazılmaz: TalkBack FilterChip'in kendi
                    // `selected` semantiğini ve etiketini doğrudan okumalıdır.
                    FilterChip(
                        selected = staple in state.selectedStaples,
                        onClick = { onAction(OnboardingAction.ToggleStaple(staple)) },
                        enabled = !state.isCompleting,
                        label = { Text(text = stringResource(staple.labelRes)) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_staple_${staple.name.lowercase(Locale.ROOT)}"),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading(text = stringResource(R.string.onboarding_defaults_time_header))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KitchenDefaultsOptions.MAX_TIME_MINUTES.forEach { timeMinutes ->
                    val tagSuffix = kitchenDefaultMaxTimeTagSuffix(timeMinutes)
                    FilterChip(
                        selected = state.maxTimeMinutes == timeMinutes,
                        onClick = { onAction(OnboardingAction.SelectMaxTime(timeMinutes)) },
                        enabled = !state.isCompleting,
                        label = { Text(text = kitchenDefaultMaxTimeLabel(timeMinutes)) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_time_$tagSuffix"),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
}

/** Nokta göstergesi; TalkBack'e tek bir "Sayfa x / y" olarak okunur. */
@Composable
private fun PageIndicator(currentPage: Int, pageCount: Int) {
    val description = stringResource(R.string.onboarding_page_indicator_desc, currentPage + 1, pageCount)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .semantics { contentDescription = description }
            .testTag("onboarding_indicator"),
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(pageCount) { index ->
            val isCurrent = index == currentPage
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(if (isCurrent) 10.dp else 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (isCurrent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
            )
        }
    }
}

private data class OnboardingPage(
    val emojiRes: Int,
    val titleRes: Int,
    val bodyRes: Int,
    /** Yalnız ilk sayfadaki "Tara → Doğrula → Pişir" şeridi. */
    val highlightRes: Int? = null,
)

private val introPages = listOf(
    OnboardingPage(
        emojiRes = R.string.onboarding_page1_emoji,
        titleRes = R.string.onboarding_page1_title,
        bodyRes = R.string.onboarding_page1_body,
        highlightRes = R.string.onboarding_page1_highlight,
    ),
    OnboardingPage(
        emojiRes = R.string.onboarding_page2_emoji,
        titleRes = R.string.onboarding_page2_title,
        bodyRes = R.string.onboarding_page2_body,
    ),
    OnboardingPage(
        emojiRes = R.string.onboarding_page3_emoji,
        titleRes = R.string.onboarding_page3_title,
        bodyRes = R.string.onboarding_page3_body,
    ),
)

private val TOTAL_PAGES = introPages.size + 1
