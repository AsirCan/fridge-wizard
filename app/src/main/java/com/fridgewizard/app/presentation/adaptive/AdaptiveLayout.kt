package com.fridgewizard.app.presentation.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * Pencere sınıfına bağlı düzen kararları (issue #26, ADR-0015).
 *
 * MVP telefon-portrait önceliklidir; bu katmanın amacı büyük ekranda "güzel"
 * olmak değil, **bozulmamak**: içerik kesilmez, etkileşim kaybolmaz, satırlar
 * okunamayacak kadar uzamaz.
 */
internal object AdaptiveLayout {

    /**
     * Tek kolonun okunabilir kaldığı üst sınır.
     *
     * 1280dp'lik bir tablette kenardan kenara uzayan bir metin satırı teknik
     * olarak "kesilmemiş" olur ama okunmaz: göz satır sonundan satır başına
     * dönerken yerini kaybeder. Material'ın tek panel için önerdiği aralığın
     * üst ucu seçildi — daha dar bir sınır (ör. 600dp) 10" tablette içeriği
     * telefon şeridine hapsediyordu.
     */
    val MAX_CONTENT_WIDTH = 840.dp
}

/**
 * Pencere boyutu sınıfı — **yapılandırmadan** türetilir.
 *
 * `calculateWindowSizeClass(activity)` bilinçli olarak kullanılmadı: bir
 * `Activity` referansı ister ve düzen kararlarını JVM'de çizilen kapıların
 * (issue #14/#15/#26) erişemediği bir yere bağlardı. `LocalConfiguration`
 * hem üretimde hem Robolectric niteleyicilerinde aynı değeri verir, yani
 * kapı gerçekten üretimdeki kararı denetler.
 *
 * Kırılma noktaları Material'ındır (600dp / 840dp); sınıflandırmayı elle
 * yazmak yerine resmi tip kullanılıyor ki eşikler bizim tanımımız olmasın.
 */
@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
internal fun rememberAppWindowSizeClass(): WindowSizeClass {
    val configuration = LocalConfiguration.current
    val widthDp = configuration.screenWidthDp
    val heightDp = configuration.screenHeightDp
    return remember(widthDp, heightDp) {
        WindowSizeClass.calculateFromSize(DpSize(widthDp.dp, heightDp.dp))
    }
}

/**
 * Gezinme rayı mı, alt çubuk mu?
 *
 * Eşik genişliktir, yönelim değil. Telefon yatayda da (891dp) raya geçer ve
 * bu istenen sonuçtur: alt çubuk yatayda zaten en kıt kaynak olan **dikey**
 * alandan 80dp yiyordu. Play'in büyük ekran kalite yönergesi de ≥600dp'de
 * rayı şart koşuyor.
 */
internal val WindowSizeClass.usesNavigationRail: Boolean
    get() = widthSizeClass != WindowWidthSizeClass.Compact

/**
 * İçerik panosu: geniş pencerelerde ortalanır ve [AdaptiveLayout.MAX_CONTENT_WIDTH]
 * ile sınırlanır. Compact'ta hiçbir şey yapmaz — telefon düzeni bu katmandan
 * önce neyse odur.
 */
@Composable
internal fun AdaptiveContentPane(
    windowSizeClass: WindowSizeClass,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = if (windowSizeClass.widthSizeClass == WindowWidthSizeClass.Compact) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .widthIn(max = AdaptiveLayout.MAX_CONTENT_WIDTH)
                    .fillMaxSize()
            },
        ) {
            content()
        }
    }
}
