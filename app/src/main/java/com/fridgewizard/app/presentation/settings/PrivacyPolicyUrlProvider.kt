package com.fridgewizard.app.presentation.settings

/**
 * Gizlilik politikasının herkese açık adresi (issue #9).
 *
 * `BuildConfig` doğrudan okunmuyor: adres varyanta göre değişiyor ve debug
 * varyantında geliştiricinin `local.properties` dosyasına bağlı. ViewModel
 * testleri o dosyaya bağlı olsaydı, aynı test bir makinede yeşil diğerinde
 * kırmızı olurdu — `CameraAvailabilityChecker` ile aynı gerekçe.
 *
 * `null` döner: adres henüz yapılandırılmadı. Ayarlar ekranı o durumda
 * bağlantı satırını **hiç çizmez**; kullanıcıya çalışmayan bir bağlantı
 * göstermek, hiç göstermemekten kötüdür.
 */
fun interface PrivacyPolicyUrlProvider {
    fun url(): String?
}
