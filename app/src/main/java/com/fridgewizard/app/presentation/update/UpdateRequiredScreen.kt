package com.fridgewizard.app.presentation.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.adaptive.AdaptiveLayout
import com.fridgewizard.app.presentation.common.BrandCard
import com.fridgewizard.app.presentation.common.BrandPrimaryCta

/**
 * Zorunlu güncelleme ekranı (issue #237).
 *
 * Sunucu 426 `UPGRADE_REQUIRED` döndürdüğünde NavHost seviyesinden açılır.
 * Alt gezinme çubuğu (geniş ekranda ray) görünür kalır; kullanıcı güncelleme
 * yapmadan da Kayıtlı Tarifler, Alışveriş Listesi, Kiler ve Pişirme Modu gibi
 * çevrimdışı özelliklere geçebilir.
 *
 * Çizim durumsuz [UpdateRequiredContent] içindedir: görsel, erişilebilirlik ve
 * adaptif kapılar onu Hilt ve Play Core kurmadan doğrudan çizer.
 */
@Composable
fun UpdateRequiredScreen(
    onNavigateToSavedRecipes: () -> Unit,
    onNavigateBack: () -> Unit,
    showOfflineAction: Boolean = true,
    viewModel: UpdateRequiredViewModel = hiltViewModel(),
    inAppUpdateLauncher: InAppUpdateLauncher = rememberInAppUpdateLauncher(
        onOutcome = { outcome ->
            viewModel.onAction(UpdateRequiredAction.UpdateFlowFinished(outcome))
        },
    ),
    onOpenPlayStore: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentLauncher by rememberUpdatedState(inAppUpdateLauncher)
    val currentOnOpenPlayStore by rememberUpdatedState(onOpenPlayStore)
    val currentOnNavigateToSavedRecipes by rememberUpdatedState(onNavigateToSavedRecipes)
    val currentOnNavigateBack by rememberUpdatedState(onNavigateBack)

    // Ek emniyet: döndürme veya beklenmedik bir kesinti yüzünden güncelleme
    // akışının sonucu hiç dönmezse ekran ON_RESUME'da düğme kilidini sıfırlar.
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAction(UpdateRequiredAction.ScreenResumed)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                UpdateRequiredEffect.StartImmediateUpdate -> {
                    val immediateOutcome = currentLauncher.startImmediateUpdate()
                    if (immediateOutcome != null) {
                        viewModel.onAction(UpdateRequiredAction.UpdateFlowFinished(immediateOutcome))
                    }
                }
                UpdateRequiredEffect.OpenPlayStore -> {
                    val customHandler = currentOnOpenPlayStore
                    if (customHandler != null) {
                        customHandler()
                    } else {
                        openPlayStoreListing(context)
                    }
                }
                UpdateRequiredEffect.NavigateToSavedRecipes -> currentOnNavigateToSavedRecipes()
                UpdateRequiredEffect.NavigateBack -> currentOnNavigateBack()
            }
        }
    }

    UpdateRequiredContent(
        state = state,
        onAction = viewModel::onAction,
        showOfflineAction = showOfflineAction,
    )
}

/**
 * Zorunlu güncelleme ekranının durumsuz gövdesi (issue #237).
 *
 * Üç ekran kapısı (görsel, erişilebilirlik, adaptif) bu gövdeyi doğrudan çizer.
 */
@Composable
internal fun UpdateRequiredContent(
    state: UpdateRequiredUiState,
    onAction: (UpdateRequiredAction) -> Unit,
    modifier: Modifier = Modifier,
    showOfflineAction: Boolean = true,
) {
    Scaffold(
        modifier = modifier,
        // Alt kenar dolgusunu alt çubuk varken `AppNavigationScaffold` yönetir;
        // burada yalnız durum çubuğu uygulanır (çift dolguyu önler).
        contentWindowInsets = WindowInsets.statusBars,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = AdaptiveLayout.MAX_CONTENT_WIDTH)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Dekoratif rozet: başlık ve gövde aynı bilgiyi metinle verir.
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .size(72.dp)
                        .clearAndSetSemantics { },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.update_required_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() }
                        .testTag("update_required_title"),
                )

                Text(
                    text = stringResource(R.string.update_required_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_required_description"),
                )

                BrandCard(
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_required_offline_note"),
                ) {
                    Text(
                        text = stringResource(R.string.update_required_offline_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                BrandPrimaryCta(
                    text = stringResource(R.string.update_required_update_button),
                    onClick = { onAction(UpdateRequiredAction.UpdateClicked) },
                    enabled = !state.isLaunchingUpdate,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("update_required_update_button"),
                )

                if (showOfflineAction) {
                    OutlinedButton(
                        onClick = { onAction(UpdateRequiredAction.BrowseSavedRecipesClicked) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 48.dp)
                            .testTag("update_required_saved_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.update_required_saved_button),
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                TextButton(
                    onClick = { onAction(UpdateRequiredAction.RetryClicked) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .testTag("update_required_retry_button"),
                ) {
                    Text(
                        text = stringResource(R.string.update_required_retry_button),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
