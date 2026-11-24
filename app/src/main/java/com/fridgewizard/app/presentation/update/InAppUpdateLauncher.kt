package com.fridgewizard.app.presentation.update

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Play In-App Updates (`AppUpdateType.IMMEDIATE`) çağrısını test edilebilir
 * bir sınır arkasına alır (issue #237).
 *
 * `com.google.android.play.core.appupdate` bağımlılığı bu dosyada izole edilir
 * (`GoogleSignInRequester` ile aynı gerekçe): ViewModel ve testler Play Core
 * sınıflarına dokunmadan sahte bir [InAppUpdateLauncher] ile koşar.
 */
fun interface InAppUpdateLauncher {
    /**
     * Play In-App Updates `IMMEDIATE` akışını başlatır.
     *
     * Sistem güncelleme Activity'si başlatıldıysa `null` döner; sonuç
     * yapılandırma değişikliğinden sağ çıkan `ActivityResultLauncher` geri
     * çağrısıyla ViewModel'e iletilir. Akış başlatılamadıysa (ör. Play
     * kullanılamıyor veya güncelleme yok) doğrudan [InAppUpdateOutcome] döner.
     */
    suspend fun startImmediateUpdate(): InAppUpdateOutcome?
}

internal const val STAGING_PACKAGE_SUFFIX = ".staging"

/**
 * Mağaza sayfası için gerçek paket adını çözer (issue #237).
 *
 * Staging varyantı `applicationIdSuffix = ".staging"` taşır; o paket Play
 * Store'da listelenmediği için sonek atılır ve üretim kaydı açılır.
 */
internal fun resolveStorePackageName(packageName: String): String =
    packageName.removeSuffix(STAGING_PACKAGE_SUFFIX)

internal fun marketStoreUri(packageName: String): String =
    "market://details?id=${resolveStorePackageName(packageName)}"

internal fun webStoreUri(packageName: String): String =
    "https://play.google.com/store/apps/details?id=${resolveStorePackageName(packageName)}"

/**
 * Google Play uygulama sayfasını açar (issue #237): önce `market://details?id=`,
 * Play Store yoksa (`ActivityNotFoundException`) `https://play.google.com/...`
 * web adresine düşer.
 */
internal fun openPlayStoreListing(
    context: Context,
    packageName: String = context.packageName,
): Boolean {
    val marketIntent = Intent(Intent.ACTION_VIEW, marketStoreUri(packageName).toUri()).apply {
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(marketIntent)
        true
    } catch (_: ActivityNotFoundException) {
        val webIntent = Intent(Intent.ACTION_VIEW, webStoreUri(packageName).toUri()).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(webIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}

/**
 * `ActivityResult` sonuç kodunu [InAppUpdateOutcome] modeline çevirir.
 *
 * `Activity.RESULT_CANCELED` kesinlikle [InAppUpdateOutcome.Cancelled] döner:
 * kullanıcı vazgeçtiğinde mağazaya zorla yönlendirme ya da otomatik yeniden
 * başlatma yapılmaz (döngü yok).
 */
internal fun mapActivityResultToOutcome(resultCode: Int): InAppUpdateOutcome = when (resultCode) {
    Activity.RESULT_OK -> InAppUpdateOutcome.Completed
    Activity.RESULT_CANCELED -> InAppUpdateOutcome.Cancelled
    else -> InAppUpdateOutcome.FallbackToStore
}

/**
 * Compose ekranında Play In-App Updates `IMMEDIATE` başlatıcısını kurar.
 *
 * Sonuç, yapılandırma değişikliğinden sağ çıkan
 * `rememberLauncherForActivityResult` geri çağrısıyla doğrudan [onOutcome]
 * üzerinden ViewModel'e iletilir; geçici bir coroutine continuation'ı tutulmaz.
 * Activity bağlamı yoksa (ör. önizleme veya Activity'siz test) doğrudan
 * [InAppUpdateOutcome.FallbackToStore] döner.
 */
@Composable
internal fun rememberInAppUpdateLauncher(
    onOutcome: (InAppUpdateOutcome) -> Unit,
): InAppUpdateLauncher {
    val activity = LocalActivity.current
    val context = activity ?: LocalContext.current
    val currentOnOutcome by rememberUpdatedState(onOutcome)
    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result: ActivityResult ->
        currentOnOutcome(mapActivityResultToOutcome(result.resultCode))
    }

    return remember(activity, context, intentSenderLauncher) {
        InAppUpdateLauncher {
            if (activity == null) {
                return@InAppUpdateLauncher InAppUpdateOutcome.FallbackToStore
            }
            startPlayImmediateUpdate(
                context = context,
                intentSenderLauncher = intentSenderLauncher,
            )
        }
    }
}

private suspend fun startPlayImmediateUpdate(
    context: Context,
    intentSenderLauncher: ActivityResultLauncher<IntentSenderRequest>,
): InAppUpdateOutcome? {
    val manager: AppUpdateManager = try {
        AppUpdateManagerFactory.create(context)
    } catch (_: Throwable) {
        return InAppUpdateOutcome.FallbackToStore
    }

    val info = awaitAppUpdateInfoOrNull(manager) ?: return InAppUpdateOutcome.FallbackToStore
    val availability = info.updateAvailability()
    val isAvailable = availability == UpdateAvailability.UPDATE_AVAILABLE ||
        availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
    if (!isAvailable || !info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
        return InAppUpdateOutcome.FallbackToStore
    }

    val started = try {
        manager.startUpdateFlowForResult(
            info,
            intentSenderLauncher,
            AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE),
        )
    } catch (_: Throwable) {
        false
    }

    return if (started) null else InAppUpdateOutcome.FallbackToStore
}

private suspend fun awaitAppUpdateInfoOrNull(manager: AppUpdateManager): AppUpdateInfo? =
    suspendCancellableCoroutine { continuation ->
        try {
            manager.appUpdateInfo
                .addOnSuccessListener { info ->
                    if (continuation.isActive) continuation.resume(info)
                }
                .addOnFailureListener {
                    if (continuation.isActive) continuation.resume(null)
                }
                .addOnCanceledListener {
                    if (continuation.isActive) continuation.resume(null)
                }
        } catch (_: Throwable) {
            if (continuation.isActive) continuation.resume(null)
        }
    }
