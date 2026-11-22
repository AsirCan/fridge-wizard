package com.fridgewizard.app.presentation.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R

/**
 * Kamera izin rationale (eğitim) bottom sheet'i (issue #4).
 * Kullanıcı izni reddettiğinde neden izin istendiğini açıklar ve tekrar izin isteme imkanı tanır.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraPermissionRationaleSheet(
    onGrantClick: () -> Unit,
    onDismissClick: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissClick,
        sheetState = sheetState,
        modifier = Modifier.testTag("camera_permission_rationale_sheet"),
    ) {
        CameraPermissionRationaleContent(
            onGrantClick = onGrantClick,
            onDismissClick = onDismissClick,
        )
    }
}

/**
 * Kamera izin gerekçesinin durumsuz gövdesi (issue #239).
 *
 * Erişilebilirlik, adaptif düzen ve görsel regresyon kapılarının
 * [ModalBottomSheet] penceresi olmadan gövdeyi doğrudan ölçebilmesi ve
 * %200 yazı ölçeğinde kaydırılabilmesi için ayrı tutulur.
 */
@Composable
internal fun CameraPermissionRationaleContent(
    onGrantClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.camera_permission_rationale_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Text(
            text = stringResource(R.string.camera_permission_rationale_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // %200 yazı ölçeğinde ve dar ekranlarda düğme metinlerinin kelime
        // ortasından bölünmemesi için `Row` yerine `FlowRow` kullanılır.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDismissClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("camera_rationale_deny_button"),
            ) {
                Text(text = stringResource(R.string.camera_permission_deny_button))
            }

            Button(
                onClick = onGrantClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("camera_rationale_grant_button"),
            ) {
                Text(text = stringResource(R.string.camera_permission_grant_button))
            }
        }
    }
}
