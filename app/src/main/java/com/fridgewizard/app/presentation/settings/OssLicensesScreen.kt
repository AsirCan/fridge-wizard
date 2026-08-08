package com.fridgewizard.app.presentation.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.common.ListSkeleton
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.produceLibraries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Kullanılan açık kaynak kütüphanelerin lisans bildirimleri (issue #19).
 *
 * Liste `res/raw/aboutlibraries.json`'dan okunur; dosyayı AboutLibraries
 * Gradle plugin'i derleme sırasında üretir. İlk kurulumda base plugin
 * uygulandığı için bu üretim hiç çalışmamış ve ekran boş açılıyordu —
 * unit test, lint ve `assembleRelease` üçü de yeşil kaldığı için fark
 * edilmemişti. Bu yüzden boş liste burada sessizce geçilmez, görünür bir
 * hata durumu olarak çizilir ve cihaz testiyle doğrulanır
 * (`OssLicensesScreenTest`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OssLicensesScreen(
    onNavigateBack: () -> Unit,
) {
    val context = LocalContext.current
    // JSON ~115 KB; okuma ve ayrıştırma composition thread'inde yapılmaz.
    val libraries by produceLibraries {
        withContext(Dispatchers.IO) {
            context.resources.openRawResource(R.raw.aboutlibraries)
                .bufferedReader()
                .use { it.readText() }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_oss_licenses_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("oss_licenses_back_button"),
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
        val loadedLibraries = libraries
        when {
            // JSON henüz okunuyor. Boş bir container çizmek yerine iskelet
            // gösterilir; aksi halde "yükleniyor" ile "üretim bozuk" durumları
            // ekranda ayırt edilemezdi.
            loadedLibraries == null -> ListSkeleton(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("oss_licenses_loading"),
            )

            loadedLibraries.libraries.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.settings_oss_licenses_unavailable),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("oss_licenses_unavailable"),
                )
            }

            else -> LibrariesContainer(
                libraries = loadedLibraries,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .testTag("oss_licenses_list"),
            )
        }
    }
}
