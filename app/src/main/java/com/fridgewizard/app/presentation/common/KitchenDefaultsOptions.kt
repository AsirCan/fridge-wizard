package com.fridgewizard.app.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.fridgewizard.app.R

/**
 * Mutfak varsayılanlarının (porsiyon ve azami süre) **tek** seçenek kaynağı
 * (issue #199).
 *
 * Aynı seçenekler hem tanıtımın 4. sayfasında hem Ayarlar'daki "Mutfak
 * varsayılanları" bölümünde görünür. İki ekranda ayrı listeler tutulsaydı
 * biri güncellenip diğeri unutulur ve kullanıcı Ayarlar'da tanıtımda hiç
 * görmediği bir değerle karşılaşırdı.
 *
 * Etiketler burada üretilmez: porsiyon ve süre metinleri tanıtımın mevcut
 * string/plurals kaynaklarıdır, [kitchenDefaultServingsLabel] ve
 * [kitchenDefaultMaxTimeLabel] onları çözer. Böylece çeviri tek yerde kalır.
 */
object KitchenDefaultsOptions {

    /** Porsiyon seçenekleri; tanıtımda varsayılan olarak bunlardan biri seçili gelir. */
    val SERVINGS: List<Int> = listOf(1, 2, 4, 6)

    /**
     * Azami süre seçenekleri (dakika). `null`, "süre sınırı yok" anlamına
     * gelir ve arayüzde [UNLIMITED_LABEL_MINUTES] ile "60 dk+" diye görünür.
     */
    val MAX_TIME_MINUTES: List<Int?> = listOf(15, 30, 45, null)

    /**
     * "Sınırsız" seçeneğinin etiketinde gösterilen eşik (dakika).
     *
     * Depoda `null` saklanır; 60 yalnız metnin parçasıdır — "60 dk+" sınır
     * koymamayı anlatan bir üst değerdir, gerçek bir sınır değil.
     */
    const val UNLIMITED_LABEL_MINUTES: Int = 60
}

/** Porsiyon seçeneğinin yerelleştirilmiş etiketi ("2" gibi, dile göre biçimlenir). */
@Composable
fun kitchenDefaultServingsLabel(servings: Int): String =
    stringResource(R.string.onboarding_servings_option, servings)

/**
 * Süre seçeneğinin yerelleştirilmiş etiketi; `null` için "60 dk+".
 *
 * Çoğul kaynağı ([R.plurals.onboarding_time_minutes]) kullanılır: bazı
 * dillerde "1 dakika" ile "15 dakika" farklı çekim gerektirir.
 */
@Composable
fun kitchenDefaultMaxTimeLabel(minutes: Int?): String = if (minutes == null) {
    stringResource(R.string.onboarding_time_unlimited, KitchenDefaultsOptions.UNLIMITED_LABEL_MINUTES)
} else {
    pluralStringResource(R.plurals.onboarding_time_minutes, minutes, minutes)
}

/** Test etiketlerinde kullanılan kararlı son ek; `null` → "unlimited". */
fun kitchenDefaultMaxTimeTagSuffix(minutes: Int?): String = minutes?.toString() ?: "unlimited"
