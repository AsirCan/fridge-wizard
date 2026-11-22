package com.fridgewizard.app.presentation.upgrade

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.domain.model.BillingPeriod
import com.fridgewizard.app.domain.model.RecipeQuota
import com.fridgewizard.app.domain.model.UpgradeOffer
import com.fridgewizard.app.presentation.adaptive.AdaptiveLayout
import com.fridgewizard.app.presentation.common.formatDayMonth
import com.fridgewizard.app.presentation.common.formatMoneyMicros
import java.util.Locale
import java.util.TimeZone

/**
 * Kota sınır ve yükseltme ekranı (issue #204).
 *
 * Fiyat hiçbir zaman tek başına gösterilmez: yapılan iş ("Bu ay senin için N tarif yazdık"),
 * ücretsiz bekleme alternatifi ve aylık/yıllık karşıtlık düzeniyle sunulur. Bayrak
 * kapalıyken ya da kota `null` iken ekran hemen kapanır ve yüzey hiç görünmez.
 */
@Composable
fun QuotaLimitScreen(
    onNavigateBack: () -> Unit,
    onStartPurchase: (String) -> Unit,
    viewModel: QuotaLimitViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is QuotaLimitEffect.StartPurchase -> onStartPurchase(effect.productId)
            }
        }
    }

    val isHidden = state is QuotaLimitUiState.Hidden
    LaunchedEffect(isHidden) {
        if (isHidden) {
            onNavigateBack()
        }
    }

    QuotaLimitContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
    )
}

/**
 * Ekranın durumsuz gövdesi (issue #14, #204).
 *
 * ViewModel ve Hilt olmadan doğrudan çizilebilir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuotaLimitContent(
    state: QuotaLimitUiState,
    onAction: (QuotaLimitAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    if (state is QuotaLimitUiState.Hidden) return

    val configuration = LocalConfiguration.current
    val locale = remember(configuration) {
        ConfigurationCompat.getLocales(configuration)[0] ?: Locale.getDefault()
    }
    val timeZone = TimeZone.getDefault()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("quota_limit_close"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.quota_limit_close_content_desc),
                        )
                    }
                },
            )
        },
    ) { padding ->
        // Geniş ekranda (tablet/katlanabilir) tek sütunu okunabilir genişlikte
        // tutup yatayda ortalar (OnboardingPages ve AdaptiveContentPane ile aynı eşik).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = AdaptiveLayout.MAX_CONTENT_WIDTH)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (state) {
                    QuotaLimitUiState.Hidden -> Unit
                    is QuotaLimitUiState.Loading -> QuotaLimitLoadingBody(
                        quota = state.quota,
                        locale = locale,
                        timeZone = timeZone,
                    )
                    is QuotaLimitUiState.Ready -> QuotaLimitReadyBody(
                        state = state,
                        locale = locale,
                        timeZone = timeZone,
                        onAction = onAction,
                        onNavigateBack = onNavigateBack,
                    )
                    is QuotaLimitUiState.Unavailable -> QuotaLimitUnavailableBody(
                        state = state,
                        locale = locale,
                        timeZone = timeZone,
                        onAction = onAction,
                        onNavigateBack = onNavigateBack,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuotaLimitLoadingBody(
    quota: RecipeQuota?,
    locale: Locale,
    timeZone: TimeZone,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 16.dp)
                .testTag("quota_limit_loading"),
        )
        if (quota != null) {
            val resetDateText = formatDayMonth(quota.resetsAtEpochMillis, locale, timeZone)
            AnchorDescriptionText(quota = quota, resetDateText = resetDateText)
        }
    }
}

@Composable
private fun QuotaLimitReadyBody(
    state: QuotaLimitUiState.Ready,
    locale: Locale,
    timeZone: TimeZone,
    onAction: (QuotaLimitAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val resetDateText = formatDayMonth(state.quota.resetsAtEpochMillis, locale, timeZone)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        QuotaLimitHeader(quota = state.quota, resetDateText = resetDateText)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            YearlyPlanCard(
                offer = state.offer,
                selected = state.selectedPeriod == BillingPeriod.YEARLY,
                locale = locale,
                onSelect = { onAction(QuotaLimitAction.SelectPlan(BillingPeriod.YEARLY)) },
            )
            MonthlyPlanCard(
                offer = state.offer,
                selected = state.selectedPeriod == BillingPeriod.MONTHLY,
                locale = locale,
                onSelect = { onAction(QuotaLimitAction.SelectPlan(BillingPeriod.MONTHLY)) },
            )
        }

        Button(
            onClick = { onAction(QuotaLimitAction.Subscribe) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("quota_limit_subscribe"),
        ) {
            val buttonLabelRes = when (state.selectedPeriod) {
                BillingPeriod.YEARLY -> R.string.quota_limit_subscribe_yearly
                BillingPeriod.MONTHLY -> R.string.quota_limit_subscribe_monthly
            }
            Text(
                text = stringResource(buttonLabelRes),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        WaitUntilResetButton(
            resetDateText = resetDateText,
            onNavigateBack = onNavigateBack,
        )

        Text(
            text = stringResource(R.string.quota_limit_play_policy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quota_limit_play_policy_note"),
        )

        // Giriş bu derlemede kapalıysa not, yapılamayacak bir eylem vaat etmemeli (issue #239).
        if (!state.isSignedIn && state.isSignInAvailable) {
            Text(
                text = stringResource(R.string.quota_limit_signed_out_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quota_limit_signed_out_note"),
            )
        }
    }
}

@Composable
private fun QuotaLimitUnavailableBody(
    state: QuotaLimitUiState.Unavailable,
    locale: Locale,
    timeZone: TimeZone,
    onAction: (QuotaLimitAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val resetDateText = formatDayMonth(state.quota.resetsAtEpochMillis, locale, timeZone)
    val reasonRes = when (state.reason) {
        CatalogUnavailableReason.Offline -> R.string.quota_limit_unavailable_offline
        CatalogUnavailableReason.BillingUnavailable -> R.string.quota_limit_unavailable_billing
        CatalogUnavailableReason.Error -> R.string.quota_limit_unavailable_error
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        QuotaLimitHeader(quota = state.quota, resetDateText = resetDateText)

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = stringResource(reasonRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(16.dp)
                    .testTag("quota_limit_unavailable_reason"),
            )
        }

        // Play faturalandırması cihazda kullanılamıyorsa yeniden denemek durumu
        // değiştirmeyeceğinden düğme gizlenir; yalnızca bekleme yolu sunulur.
        if (state.reason != CatalogUnavailableReason.BillingUnavailable) {
            Button(
                onClick = { onAction(QuotaLimitAction.Retry) },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("quota_limit_retry"),
            ) {
                Text(text = stringResource(R.string.quota_limit_retry))
            }
        }

        WaitUntilResetButton(
            resetDateText = resetDateText,
            onNavigateBack = onNavigateBack,
        )
    }
}

@Composable
private fun QuotaLimitHeader(
    quota: RecipeQuota,
    resetDateText: String,
) {
    Text(
        text = stringResource(R.string.quota_limit_title, quota.limit),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .semantics { heading() }
            .testTag("quota_limit_title"),
    )
    AnchorDescriptionText(quota = quota, resetDateText = resetDateText)
}

@Composable
private fun AnchorDescriptionText(
    quota: RecipeQuota,
    resetDateText: String,
) {
    Text(
        text = stringResource(
            R.string.quota_limit_anchor_description,
            quota.used,
            resetDateText,
            quota.limit,
        ),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("quota_limit_anchor_description"),
    )
}

@Composable
private fun WaitUntilResetButton(
    resetDateText: String,
    onNavigateBack: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        TextButton(
            onClick = onNavigateBack,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .testTag("quota_limit_wait"),
        ) {
            Text(text = stringResource(R.string.quota_limit_wait_until, resetDateText))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearlyPlanCard(
    offer: UpgradeOffer,
    selected: Boolean,
    locale: Locale,
    onSelect: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val primaryTextColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryTextColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    val perMonthFormatted = formatMoneyMicros(offer.yearlyPerMonthMicros, offer.currencyCode, locale)
    val yearlyTotalFormatted = formatMoneyMicros(offer.yearly.priceAmountMicros, offer.currencyCode, locale)
    val perRecipeFormatted = formatMoneyMicros(offer.perRecipeMicros, offer.currencyCode, locale)

    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .testTag("quota_limit_yearly_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // `FlowRow` kullanımı: %200 yazı ölçeğinde başlık ile rozetler yan
            // yana sıkışırsa rozetler alt satıra iner, metin ezilmez (issue #15).
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.quota_limit_yearly_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = primaryTextColor,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    offer.savingsPercent?.let { savings ->
                        PlanBadge(
                            text = stringResource(R.string.quota_limit_savings_badge, savings),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                    if (selected) {
                        SelectedPlanBadge()
                    }
                }
            }

            Text(
                text = stringResource(R.string.quota_limit_yearly_per_month, perMonthFormatted),
                style = MaterialTheme.typography.headlineSmall,
                color = primaryTextColor,
            )
            Text(
                text = stringResource(R.string.quota_limit_yearly_total, yearlyTotalFormatted),
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryTextColor,
            )
            Text(
                text = stringResource(R.string.quota_limit_yearly_unit_value, perRecipeFormatted),
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyPlanCard(
    offer: UpgradeOffer,
    selected: Boolean,
    locale: Locale,
    onSelect: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val monthlyFormatted = formatMoneyMicros(offer.monthly.priceAmountMicros, offer.currencyCode, locale)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        CardDefaults.outlinedCardBorder()
    }

    OutlinedCard(
        shape = shape,
        colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .testTag("quota_limit_monthly_card"),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.quota_limit_monthly_label, monthlyFormatted),
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
            )
            if (selected) {
                SelectedPlanBadge()
            }
        }
    }
}

@Composable
private fun SelectedPlanBadge() {
    PlanBadge(
        text = stringResource(R.string.quota_limit_selected_badge),
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    )
}

@Composable
private fun PlanBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    border: BorderStroke? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        border = border,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
