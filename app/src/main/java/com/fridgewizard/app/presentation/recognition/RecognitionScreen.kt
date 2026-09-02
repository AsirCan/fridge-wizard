package com.fridgewizard.app.presentation.recognition

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Ingredient
import com.fridgewizard.app.presentation.common.AnimatedItemColumn
import com.fridgewizard.app.presentation.common.ListSkeleton
import com.fridgewizard.app.presentation.common.rememberSkeletonVisible
import com.fridgewizard.app.presentation.common.toMessageRes
import com.fridgewizard.app.ui.theme.MotionTokens
import com.fridgewizard.app.ui.theme.motionTween
import kotlin.math.roundToInt

import androidx.compose.material3.OutlinedButton

/**
 * Fotoğraftan malzeme tanıma: Photo Picker ile görsel seçilir veya CameraX
 * ile fotoğraf çekilir, adaylar güven skoruyla listelenir, kullanıcı doğruladıklarını malzemelerine ekler.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecognitionScreen(
    onNavigateBack: () -> Unit,
    onNavigateToCamera: () -> Unit = {},
    viewModel: RecognitionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let { viewModel.onAction(RecognitionAction.ImagePicked(it.toString())) }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                RecognitionEffect.SelectionPublished -> onNavigateBack()
                RecognitionEffect.NavigateToCamera -> onNavigateToCamera()
            }
        }
    }

    RecognitionContent(
        state = state,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onPickPhoto = {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
    )
}

/**
 * Ekranın durumsuz gövdesi (issue #14).
 *
 * Foto seçici de dışarıda kaldı: `rememberLauncherForActivityResult` bir
 * Activity sonuç kaydına bağlanır, ekran görüntüsü testinde böyle bir sahip
 * yok. Buradan yalnız "seç" niyeti dışarı verilir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecognitionContent(
    state: RecognitionUiState,
    onAction: (RecognitionAction) -> Unit,
    onNavigateBack: () -> Unit,
    onPickPhoto: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.title_recognition)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_content_desc),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.recognition_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.recognition_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            if (state.isCameraAvailable) {
                OutlinedButton(
                    onClick = { onAction(RecognitionAction.TakePhotoClicked) },
                    enabled = !state.isProcessing,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("take_photo_button"),
                ) {
                    Text(text = stringResource(R.string.camera_emoji), fontSize = 18.sp)
                    Text(
                        text = stringResource(R.string.recognition_take_photo_button),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }

            Button(
                onClick = onPickPhoto,
                enabled = !state.isProcessing,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("pick_photo_button"),
            ) {
                Text(
                    text = stringResource(R.string.recognition_pick_button),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            // Gelecek aday listesinin biçimi önceden çizilir (issue #36).
            if (rememberSkeletonVisible(state.isProcessing)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp)
                        .testTag("loading_indicator"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.recognition_processing),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ListSkeleton(rowCount = 3)
                }
            }

            state.error?.let { error ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(error.toMessageRes()),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("error_text"),
                    )
                }
            }

            // Adaylar tanıma bitince topluca gelir; tek tek belirmeleri sonucun
            // "yazıldığı" hissini verir (issue #25).
            AnimatedItemColumn(
                items = state.candidates,
                keyOf = { it.id },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { candidate ->
                CandidateCard(
                    candidate = candidate,
                    selected = candidate.id in state.selectedIds,
                    onToggle = { onAction(RecognitionAction.ToggleCandidate(candidate.id)) },
                )
            }

            if (state.hasResult) {
                Button(
                    onClick = { onAction(RecognitionAction.ConfirmSelection) },
                    enabled = state.canConfirm,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("confirm_selection_button"),
                ) {
                    Text(
                        text = stringResource(R.string.recognition_confirm_button),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

/** Tanıma adayı kartı: seçim vurgusu + güven bilgisi + düşük güven uyarısı. */
@Composable
private fun CandidateCard(
    candidate: Ingredient,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    // Seçim vurgusu geçişle gelir: birden çok aday hızlıca işaretlenirken
    // hangisine dokunulduğu göz tarafından takip edilebilir.
    val colorSpec = motionTween<Color>(MotionTokens.DURATION_SHORT_MILLIS)
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = colorSpec,
        label = "candidateContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = colorSpec,
        label = "candidateContent",
    )
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            // Seçim eylemi satırın tamamında (issue #15): ayrık onay kutusu
            // TalkBack'te aday adından kopuk bir "işaretli, onay kutusu"
            // olarak okunuyordu. Tek düğüm hem adı hem durumu duyurur.
            modifier = Modifier
                .toggleable(
                    value = selected,
                    onValueChange = { onToggle() },
                    role = Role.Checkbox,
                )
                .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // `minimumInteractiveComponentSize`: `onCheckedChange = null` ile kutu
            // tıklanabilir sayılmaz ve 48dp'lik payını yitirir; boşluk açıkça
            // isteniyor ki yerleşim değişmesin (bkz. ShoppingListScreen).
            Checkbox(
                checked = selected,
                onCheckedChange = null,
                modifier = Modifier.minimumInteractiveComponentSize(),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = candidate.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = contentColor,
                )
                candidate.confidence?.let { confidence ->
                    Text(
                        text = stringResource(
                            R.string.recognition_confidence,
                            (confidence * 100).roundToInt(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Rozet satırın yanında değil, adın **altında** (issue #15).
                // Yanındayken ağırlıksız bir kardeşti: kendi doğal genişliğini
                // önce alıyor, adın sütunu artan yere sıkışıyordu. %200 yazı
                // ölçeğinde artan yer sıfıra düştü ve "Patlıcan" harf harf alt
                // alta dizildi. Sütunun içinde rozet aynı genişliği paylaşır,
                // kimseyi ezmez; TalkBack sırası da doğru okur:
                // ad → güven → uyarı.
                if (candidate.isLowConfidence) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.recognition_low_confidence),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
