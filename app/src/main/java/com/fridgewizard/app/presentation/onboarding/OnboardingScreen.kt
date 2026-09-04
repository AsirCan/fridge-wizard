package com.fridgewizard.app.presentation.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.account.GoogleSignInButton
import kotlinx.coroutines.launch

/**
 * İlk açılış tanıtımı (issue #22, ROADMAP §12a F7): değer önerisi, yapay zekâ
 * doğrulama beklentisi ve gizlilik özeti.
 *
 * Ekran iki parçadır: burada yalnız ViewModel bağlantısı vardır, sayfaların
 * kendisi durumsuz [OnboardingPages] içindedir — cihaz testi sayfaları
 * DataStore bayrağından bağımsız render edebilsin diye.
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
        // Atlama da tamamlama sayılır: kullanıcı tanıtımı bir daha görmez.
        onSkip = { viewModel.onAction(OnboardingAction.Skip) },
        onFinish = { viewModel.onAction(OnboardingAction.Finish) },
        onSignIn = { viewModel.onAction(OnboardingAction.FinishWithSignIn) },
        isCompleting = state.isCompleting,
        isSignInAvailable = state.isSignInAvailable,
    )
}

/**
 * Tanıtımın durumsuz gövdesi. Sayfa konumu `rememberPagerState` içinde
 * `rememberSaveable` ile tutulur; ekran döndürmede ve süreç ölümünde korunur.
 */
@Composable
fun OnboardingPages(
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    /** Bayrak yazılırken çıkış düğmeleri kilitlenir; ikinci dokunuş yutulur. */
    isCompleting: Boolean = false,
    /** Son sayfadaki isteğe bağlı giriş teklifi (issue #103). */
    onSignIn: () -> Unit = {},
    isSignInAvailable: Boolean = false,
) {
    val pagerState = rememberPagerState(pageCount = { onboardingPages.size })
    val coroutineScope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == onboardingPages.lastIndex

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Atla yalnız son sayfadan önce anlamlı; kutu her sayfada aynı
            // yüksekliği kaplar ki sayfa içeriği yerinden oynamasın.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (!isLastPage) {
                    TextButton(
                        onClick = onSkip,
                        enabled = !isCompleting,
                        modifier = Modifier.testTag("onboarding_skip_button"),
                    ) {
                        Text(text = stringResource(R.string.onboarding_skip))
                    }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .testTag("onboarding_pager"),
            ) { pageIndex ->
                OnboardingPageContent(page = onboardingPages[pageIndex], pageIndex = pageIndex)
            }

            PageIndicator(
                currentPage = pagerState.currentPage,
                pageCount = onboardingPages.size,
            )

            // Giriş teklifi yalnız son sayfada ve **"Başlayalım"ın üstünde**:
            // birincil eylem her zaman devam etmek. Yan yana konsalardı ikisi
            // eşit ağırlıkta görünür ve teklif bir seçim kapısına dönüşürdü —
            // ADR-0021 Karar 1 giriş isteğe bağlı diyor (issue #103).
            if (isLastPage && isSignInAvailable) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GoogleSignInButton(
                        onClick = onSignIn,
                        enabled = !isCompleting,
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
                if (isLastPage) {
                    Button(
                        onClick = onFinish,
                        enabled = !isCompleting,
                        modifier = Modifier.testTag("onboarding_start_button"),
                    ) {
                        Text(text = stringResource(R.string.onboarding_start))
                    }
                } else {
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

private val onboardingPages = listOf(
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
