package com.fridgewizard.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Cuisines
import com.fridgewizard.app.core.model.DietTags
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.RecipeRequest
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.presentation.common.KitchenDefaultsOptions
import com.fridgewizard.app.presentation.common.PickerGroup
import com.fridgewizard.app.presentation.common.SearchablePickerSheet
import com.fridgewizard.app.presentation.common.TabHeader
import com.fridgewizard.app.presentation.common.cuisineLabel
import com.fridgewizard.app.presentation.common.cuisineRegionLabel
import com.fridgewizard.app.presentation.common.dietCategoryLabel
import com.fridgewizard.app.presentation.common.dietTagLabel
import com.fridgewizard.app.presentation.common.kitchenDefaultMaxTimeLabel
import com.fridgewizard.app.presentation.common.kitchenDefaultMaxTimeTagSuffix
import com.fridgewizard.app.presentation.common.kitchenDefaultServingsLabel
import com.fridgewizard.app.presentation.quota.QuotaIndicator
import com.fridgewizard.shared.contract.RecipeRequestLimits

/** Ayarlar sekmesi: tarif dili, diyet ve alerjen tercihleri (Faz 6b F1). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToOnboarding: () -> Unit,
    onNavigateToOssLicenses: () -> Unit,
    onOpenPrivacyPolicy: (String) -> Unit,
    onNavigateToAccount: () -> Unit,
    onNavigateToAisleSettings: () -> Unit,
    onOpenQuotaLimit: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val dataClearedMessage = stringResource(R.string.settings_data_cleared_confirmation)
    val dataClearFailedMessage = stringResource(R.string.settings_data_clear_failed)

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SettingsEffect.UserDataCleared -> snackbarHostState.showSnackbar(dataClearedMessage)
                SettingsEffect.ClearDataFailed -> snackbarHostState.showSnackbar(dataClearFailedMessage)
            }
        }
    }

    SettingsContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateToOnboarding = onNavigateToOnboarding,
        onNavigateToOssLicenses = onNavigateToOssLicenses,
        onOpenPrivacyPolicy = onOpenPrivacyPolicy,
        onNavigateToAccount = onNavigateToAccount,
        onNavigateToAisleSettings = onNavigateToAisleSettings,
        onOpenQuotaLimit = onOpenQuotaLimit,
        snackbarHostState = snackbarHostState,
    )
}

/** Ekranın durumsuz gövdesi (issue #14). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToOssLicenses: () -> Unit,
    onOpenPrivacyPolicy: (String) -> Unit,
    onNavigateToAccount: () -> Unit,
    onNavigateToAisleSettings: () -> Unit,
    onOpenQuotaLimit: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    // Bottom sheet görünürlükleri — saf UI state olduğu için ViewModel'de tutulmaz.
    var isDietSheetVisible by rememberSaveable { mutableStateOf(false) }
    var isCuisineSheetVisible by rememberSaveable { mutableStateOf(false) }

    if (state.isClearDataDialogVisible) {
        ClearDataConfirmationDialog(
            isClearing = state.isClearingData,
            onConfirm = { onAction(SettingsAction.ConfirmClearAllData) },
            onDismiss = { onAction(SettingsAction.DismissClearDataDialog) },
        )
    }

    // ── Diyet bottom sheet ──
    if (isDietSheetVisible) {
        SearchablePickerSheet(
            title = stringResource(R.string.settings_diet_sheet_title),
            groups = DietTags.CATEGORIZED.map { group ->
                PickerGroup(groupKey = group.categoryKey, items = group.tags)
            },
            selectedItems = state.dietTags,
            singleSelect = false,
            labelResolver = { tag -> dietTagLabel(tag) },
            groupLabelResolver = { key -> dietCategoryLabel(key) },
            onItemToggle = { tag -> onAction(SettingsAction.ToggleDietTag(tag)) },
            onDismiss = { isDietSheetVisible = false },
        )
    }

    // ── Mutfak bottom sheet ──
    if (isCuisineSheetVisible) {
        SearchablePickerSheet(
            title = stringResource(R.string.settings_cuisine_sheet_title),
            groups = Cuisines.CATEGORIZED.map { group ->
                PickerGroup(groupKey = group.regionKey, items = group.cuisines)
            },
            selectedItems = state.preferredCuisine?.let { setOf(it) } ?: emptySet(),
            singleSelect = true,
            labelResolver = { cuisine -> cuisineLabel(cuisine) },
            groupLabelResolver = { key -> cuisineRegionLabel(key) },
            onItemToggle = { cuisine ->
                val newValue = if (cuisine == state.preferredCuisine) null else cuisine
                onAction(SettingsAction.SetPreferredCuisine(newValue))
            },
            onDismiss = { isCuisineSheetVisible = false },
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            TabHeader(
                emoji = stringResource(R.string.settings_header_emoji),
                title = stringResource(R.string.title_settings),
                modifier = Modifier.fillMaxWidth(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_language_header),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.settings_language_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PreferenceRadioOption(
                        label = stringResource(R.string.settings_language_device),
                        selected = !state.isLoading && state.preferredLanguage == null,
                        testTag = "language_option_device",
                        onSelect = { onAction(SettingsAction.SetPreferredLanguage(null)) },
                    )
                    PreferenceRadioOption(
                        label = stringResource(R.string.settings_language_turkish),
                        selected = state.preferredLanguage == RecipeLanguage.TURKISH,
                        testTag = "language_option_turkish",
                        onSelect = {
                            onAction(SettingsAction.SetPreferredLanguage(RecipeLanguage.TURKISH))
                        },
                    )
                    PreferenceRadioOption(
                        label = stringResource(R.string.settings_language_english),
                        selected = state.preferredLanguage == RecipeLanguage.ENGLISH,
                        testTag = "language_option_english",
                        onSelect = {
                            onAction(SettingsAction.SetPreferredLanguage(RecipeLanguage.ENGLISH))
                        },
                    )
                }

                // ── Tema ──
                // Dil seçiciyle aynı kalıp: `selectableGroup` + radyo satırları.
                // TalkBack bunu "3 seçenekten 1'i" diye okur; ayrı bir anahtar
                // ya da üç durumlu düğme aynı anlamı vermezdi.
                Text(
                    text = stringResource(R.string.settings_theme_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_theme_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PreferenceRadioOption(
                        label = stringResource(R.string.settings_theme_system),
                        // `!state.isLoading` koşulu dil seçicideki ile aynı
                        // nedenle: yükleme sırasında hiçbir seçenek işaretli
                        // görünmemeli, yoksa kullanıcı henüz okunmamış bir
                        // tercihi seçilmiş sanır.
                        selected = !state.isLoading && state.themeMode == ThemeMode.SYSTEM,
                        testTag = "theme_option_system",
                        onSelect = { onAction(SettingsAction.SetThemeMode(ThemeMode.SYSTEM)) },
                    )
                    PreferenceRadioOption(
                        label = stringResource(R.string.settings_theme_light),
                        selected = state.themeMode == ThemeMode.LIGHT,
                        testTag = "theme_option_light",
                        onSelect = { onAction(SettingsAction.SetThemeMode(ThemeMode.LIGHT)) },
                    )
                    PreferenceRadioOption(
                        label = stringResource(R.string.settings_theme_dark),
                        selected = state.themeMode == ThemeMode.DARK,
                        testTag = "theme_option_dark",
                        onSelect = { onAction(SettingsAction.SetThemeMode(ThemeMode.DARK)) },
                    )
                }

                // ── Diyet tercihleri ──
                Text(
                    text = stringResource(R.string.settings_diet_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_diet_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Popüler kümede olmayan seçili diyetler daraltılmış görünümde
                // gizli kalmasın diye popülerlerin ardından eklenir.
                val extraSelectedDiets = state.dietTags
                    .filter { it.isNotBlank() && it !in DietTags.POPULAR }
                    .sorted()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (DietTags.POPULAR + extraSelectedDiets).forEach { tag ->
                        FilterChip(
                            selected = tag in state.dietTags,
                            onClick = { onAction(SettingsAction.ToggleDietTag(tag)) },
                            label = { Text(text = dietTagLabel(tag)) },
                            modifier = Modifier.testTag("diet_tag_$tag"),
                        )
                    }
                }
                // "Tümünü gör" butonu
                val dietSelectedCount = state.dietTags.size
                TextButton(
                    onClick = { isDietSheetVisible = true },
                    modifier = Modifier.testTag("diet_show_all_button"),
                ) {
                    Text(
                        text = if (dietSelectedCount > 0) {
                            stringResource(R.string.settings_diet_show_all, dietSelectedCount)
                        } else {
                            stringResource(R.string.settings_diet_show_all_none)
                        },
                    )
                }

                // ── Alerjenler ──
                Text(
                    text = stringResource(R.string.settings_allergen_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_allergen_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.allergenDraft,
                        onValueChange = { onAction(SettingsAction.UpdateAllergenDraft(it)) },
                        label = { Text(stringResource(R.string.settings_allergen_hint)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("allergen_input"),
                    )
                    FilledTonalButton(
                        onClick = { onAction(SettingsAction.AddAllergen) },
                        modifier = Modifier.testTag("allergen_add_button"),
                    ) {
                        Text(text = stringResource(R.string.ingredient_add_button))
                    }
                }
                if (state.isAllergenLimitReached) {
                    Text(
                        text = stringResource(R.string.settings_allergen_limit, RecipeRequestLimits.MAX_ALLERGENS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("allergen_limit_text"),
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.allergens.forEach { allergen ->
                        InputChip(
                            selected = false,
                            onClick = { onAction(SettingsAction.RemoveAllergen(allergen)) },
                            label = { Text(text = allergen) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(
                                        R.string.settings_allergen_remove_desc,
                                        allergen,
                                    ),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }

                // ── Mutfak tercihi (issue #23) ──
                Text(
                    text = stringResource(R.string.settings_cuisine_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_cuisine_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Popüler kümede olmayan seçili mutfak daraltılmış görünümde
                // gizli kalmasın ve tek dokunuşla kaldırılabilsin.
                val extraSelectedCuisine = state.preferredCuisine
                    ?.takeIf { it.isNotBlank() && it !in Cuisines.POPULAR }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (Cuisines.POPULAR + listOfNotNull(extraSelectedCuisine)).forEach { cuisine ->
                        val selected = state.preferredCuisine == cuisine
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onAction(
                                    SettingsAction.SetPreferredCuisine(if (selected) null else cuisine),
                                )
                            },
                            label = { Text(text = cuisineLabel(cuisine)) },
                            modifier = Modifier.testTag("cuisine_$cuisine"),
                        )
                    }
                }
                // "Tümünü gör" butonu
                TextButton(
                    onClick = { isCuisineSheetVisible = true },
                    modifier = Modifier.testTag("cuisine_show_all_button"),
                ) {
                    Text(text = stringResource(R.string.settings_cuisine_show_all))
                }

                // ── Mutfak varsayılanları (issue #199) ──
                // Tanıtımın "Hepsi sonradan Ayarlar'dan düzenlenir" sözü burada
                // tutulur: porsiyon ve süre seçenekleri tanıtımla aynı listeden
                // (`KitchenDefaultsOptions`) gelir, etiketler aynı string
                // kaynaklarından çözülür. Kiler malzemeleri burada tekrarlanmaz;
                // onlar Kiler ekranından düzenlenir.
                Text(
                    text = stringResource(R.string.settings_defaults_header),
                    style = MaterialTheme.typography.titleMedium,
                    // Bölüm başlığı TalkBack'te başlık olarak okunur (tanıtımın
                    // bölüm başlıklarıyla aynı semantik).
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .semantics { heading() }
                        .testTag("kitchen_defaults_header"),
                )
                Text(
                    text = stringResource(R.string.settings_defaults_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.onboarding_defaults_servings_header),
                    style = MaterialTheme.typography.bodyLarge,
                )
                // Tek doğruluk kaynağı DataStore: kayıtlı değer seçenek
                // listesinde yoksa hiçbir segment seçili görünmez (uydurma bir
                // seçim göstermek yanlış olurdu).
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    KitchenDefaultsOptions.SERVINGS.forEachIndexed { index, servingsOption ->
                        SegmentedButton(
                            selected = state.defaultServings == servingsOption,
                            onClick = {
                                onAction(SettingsAction.SetDefaultServings(servingsOption))
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = KitchenDefaultsOptions.SERVINGS.size,
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("kitchen_defaults_servings_$servingsOption"),
                        ) {
                            Text(text = kitchenDefaultServingsLabel(servingsOption))
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.onboarding_defaults_time_header),
                    style = MaterialTheme.typography.bodyLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KitchenDefaultsOptions.MAX_TIME_MINUTES.forEach { timeMinutes ->
                        FilterChip(
                            selected = state.defaultMaxTimeMinutes == timeMinutes,
                            onClick = {
                                onAction(SettingsAction.SetDefaultMaxTime(timeMinutes))
                            },
                            label = { Text(text = kitchenDefaultMaxTimeLabel(timeMinutes)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag(
                                    "kitchen_defaults_time_${
                                        kitchenDefaultMaxTimeTagSuffix(timeMinutes)
                                    }",
                                ),
                        )
                    }
                }

                // Hesap (issue #103, #230): giriş isteğe bağlıdır ve hiçbir işlevi
                // kilitlemez. Detay ayrı tam ekranda; burada yalnız durum ve
                // giriş kapısı var. Giriş bu derlemede kapalıysa ve kayıtlı bir
                // oturum yoksa bölüm gizlenir: yerel veri silme zaten aşağıda
                // doğrudan erişilebilirdir, kullanıcı "kullanılamıyor" ölü ekranına
                // götürülmez.
                if (state.isSignInAvailable || state.accountEmail != null) {
                    Text(
                        text = stringResource(R.string.account_settings_header),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = state.accountEmail?.let {
                            stringResource(R.string.account_settings_signed_in, it)
                        } ?: stringResource(R.string.account_settings_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("settings_account_status"),
                    )
                    FilledTonalButton(
                        onClick = onNavigateToAccount,
                        modifier = Modifier.testTag("open_account_button"),
                    ) {
                        Text(text = stringResource(R.string.account_settings_button))
                    }
                }
                state.quota?.let { quota ->
                    QuotaIndicator(
                        quota = quota,
                        onSeeOptions = onOpenQuotaLimit,
                    )
                }

                // ── Öğrenilen alışveriş sırası (issue #155) ──
                Text(
                    text = stringResource(R.string.settings_aisle_learning_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    // Davranışsal veri işlendiği için ne toplandığı ve
                    // cihazdan çıkmadığı **ekranda** yazılı; gizlilik
                    // politikasına gömülü kalması yeterli olmazdı.
                    text = stringResource(R.string.settings_aisle_learning_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = state.isAisleOrderLearningEnabled,
                            onValueChange = { onAction(SettingsAction.SetAisleOrderLearning(it)) },
                            role = Role.Switch,
                        )
                        .testTag("aisle_learning_switch"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Switch(checked = state.isAisleOrderLearningEnabled, onCheckedChange = null)
                    Text(
                        text = stringResource(R.string.settings_aisle_learning_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                }
                // Sıfırlama yalnız öğrenme açıkken sunulur: kapalıyken
                // silinecek bir şey görünmüyor ve düğme kullanıcıya var
                // olmayan bir durumu ima ederdi.
                if (state.isAisleOrderLearningEnabled) {
                    FilledTonalButton(
                        onClick = { onAction(SettingsAction.ResetAisleOrderLearning) },
                        modifier = Modifier.testTag("aisle_learning_reset_button"),
                    ) {
                        Text(text = stringResource(R.string.settings_aisle_learning_reset))
                    }
                }

                // Reyon yönetimi (issue #154): alışveriş listesinin sırası
                // buradan düzenlenir. Ayarlarda duruyor çünkü alışveriş
                // sırasında değil, alışverişten **önce** bir kez yapılan iş.
                Text(
                    text = stringResource(R.string.aisle_settings_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.aisle_settings_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = onNavigateToAisleSettings,
                    modifier = Modifier.testTag("open_aisle_settings_button"),
                ) {
                    Text(text = stringResource(R.string.aisle_settings_button))
                }

                // Tanıtım (issue #22): ilk açılışta bir kez gösterilir, buradan
                // her zaman yeniden açılabilir — gizlilik özeti de orada.
                Text(
                    text = stringResource(R.string.settings_onboarding_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_onboarding_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = onNavigateToOnboarding,
                    modifier = Modifier.testTag("show_onboarding_button"),
                ) {
                    Text(text = stringResource(R.string.settings_onboarding_button))
                }
                if (state.isRestoreKitchenReadinessVisible) {
                    OutlinedButton(
                        onClick = { onAction(SettingsAction.RestoreKitchenReadinessCard) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("restore_readiness_card_button"),
                    ) {
                        Text(text = stringResource(R.string.settings_restore_readiness_card_button))
                    }
                }

                // Gizlilik politikası (issue #9). Satır yalnız adres
                // yapılandırıldığında çizilir: Play politikayı herkese açık bir
                // URL'de şart koşuyor ve o adres gelmeden buraya konacak her
                // şey kullanıcıyı çalışmayan bir bağlantıya götürürdü.
                val privacyPolicyUrl = state.privacyPolicyUrl
                if (privacyPolicyUrl != null) {
                    Text(
                        text = stringResource(R.string.settings_privacy_header),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = { onOpenPrivacyPolicy(privacyPolicyUrl) },
                        modifier = Modifier.testTag("privacy_policy_button"),
                    ) {
                        Text(text = stringResource(R.string.settings_privacy_button))
                    }
                }

                // Açık kaynak lisans bildirimleri (issue #19): liste derleme
                // sırasında bağımlılıklardan üretilir, elle güncellenmez.
                Text(
                    text = stringResource(R.string.settings_oss_licenses_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_oss_licenses_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = onNavigateToOssLicenses,
                    modifier = Modifier.testTag("show_oss_licenses_button"),
                ) {
                    Text(text = stringResource(R.string.settings_oss_licenses_button))
                }

                // Verileri yönet (issue #18): saklananın özeti + tek işlemle
                // geri alınamaz toplu silme. Onay diyaloğuyla korunur.
                Text(
                    text = stringResource(R.string.settings_data_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    text = stringResource(R.string.settings_data_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { onAction(SettingsAction.RequestClearAllData) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                    modifier = Modifier.testTag("delete_all_data_button"),
                ) {
                    Text(text = stringResource(R.string.settings_data_delete_button))
                }
            }
        }
    }
}

/**
 * Geri alınamazlık uyarısı içeren onay diyaloğu (issue #18). Yanlış dokunmaya
 * karşı onay ve iptal ayrı düğmelerde; silme sürerken onay düğmesi devre dışıdır.
 */
@Composable
private fun ClearDataConfirmationDialog(
    isClearing: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.settings_data_dialog_title)) },
        text = { Text(text = stringResource(R.string.settings_data_dialog_message)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = !isClearing,
                modifier = Modifier.testTag("delete_all_data_confirm"),
            ) {
                Text(text = stringResource(R.string.settings_data_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.settings_data_dialog_cancel))
            }
        },
        modifier = Modifier.testTag("delete_all_data_dialog"),
    )
}

/** Seçilebilir dil kartı: seçiliyken birincil kapsayıcı renkle vurgulanır. */
@Composable
private fun PreferenceRadioOption(
    label: String,
    selected: Boolean,
    testTag: String,
    onSelect: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onSelect,
                role = Role.RadioButton,
            )
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}
