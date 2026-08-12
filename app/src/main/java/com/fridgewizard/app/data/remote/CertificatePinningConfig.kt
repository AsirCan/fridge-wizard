package com.fridgewizard.app.data.remote

import okhttp3.CertificatePinner

/**
 * Sunucu açık anahtarı (SPKI) pinlemesi — OkHttp katmanı (issue #37, ADR-0016).
 *
 * Pinler kaynak kodda **tutulmaz**: adresin kendisi gibi build zamanında
 * `local.properties` ya da ortam değişkeninden gelir ve `BuildConfig.API_PINS`
 * alanına yazılır (bkz. `app/build.gradle.kts` → `environmentPins`). Aynı
 * değerler üretilen `network_security_config.xml` dosyasına da gider; iki kapı
 * tek kaynaktan beslendiği için ayrışamaz.
 *
 * Neden platform yapılandırmasının yanında **bir de** OkHttp pinleyicisi:
 * NSC'nin `expiration` tarihi geçtiğinde platform pinlemeyi **uygulamayı
 * bırakır** (bilinçli bir kilitlenme sübabı). OkHttp katmanının böyle bir
 * sübabı yoktur ve JVM testinde doğrulanabilir. Gerekçenin tamamı ADR-0016'da.
 *
 * Pin biçimi doğrulaması burada da yapılır ama **asgari pin sayısı** (yedek
 * anahtar zorunluluğu) yalnız build zamanında denetlenir: kilitlenme anında
 * tek pinle acil sürüm çıkarma yolunu çalışma zamanında kapatmanın güvenlik
 * kazancı yok, maliyeti var (bkz. `docs/pin-rotasyon-runbook.md`).
 */
object CertificatePinningConfig {

    /**
     * OkHttp'nin beklediği pin biçimi: SHA-256 özeti 32 bayt → base64'te
     * 43 karakter + tek dolgu karakteri. Uzunluğun sabitlenmesi, sertifika
     * parmak izinin (yanlışlıkla) SPKI pini yerine yapıştırılması gibi
     * hataları yakalar.
     */
    private val PIN_PATTERN = Regex("^sha256/[A-Za-z0-9+/]{43}=$")

    /**
     * Pin listesini [CertificatePinner]'a çevirir.
     *
     * @param host pinlenecek konak adı; boşsa pinleme kurulmaz.
     * @param rawPins virgülle ayrılmış `sha256/…=` değerleri; boşsa pinleme
     *   kurulmaz. Pinsiz derleme meşrudur: debug QA mock'u ve adresi henüz
     *   yapılandırılmamış release yer tutucusu (`https://api.invalid/`) ağa
     *   zaten çıkmaz.
     * @throws IllegalArgumentException pin biçimi bozuksa. Sessizce atlamak,
     *   pinleme kurulmuş sanılan bir sürümün korumasız yayımlanması demekti.
     */
    fun create(host: String, rawPins: String): CertificatePinner? {
        val pins = rawPins.split(',').map(String::trim).filter(String::isNotEmpty)
        if (host.isBlank() || pins.isEmpty()) return null

        val invalid = pins.filterNot(PIN_PATTERN::matches)
        require(invalid.isEmpty()) {
            "Geçersiz sertifika pini (beklenen biçim sha256/<43 karakter base64>=): " +
                invalid.joinToString()
        }

        return CertificatePinner.Builder()
            .apply { pins.forEach { add(host, it) } }
            .build()
    }
}
