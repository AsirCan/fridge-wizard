package com.fridgewizard.buildlogic

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * Üretim derlemesi (`-PrequireProductionConfig=true`) yapılandırma kapısı (issue #230).
 *
 * `requireReleaseSigning` ile aynı kalıbı izler: bayrak kapalıyken yerel
 * `assembleRelease` (R8 / shrinker doğrulaması) ve nightly `release-build`
 * yer tutucu adreslerle çalışmaya devam eder; bayrak açıkken (`release.yml`)
 * eksik veya yer tutucu üretim girdisi yapılandırma aşamasında derlemeyi kırar.
 *
 * Böylece Play'e yüklenebilecek imzalı bir AAB'nin sessizce `FakeRecipeRepository`
 * (`https://api.invalid/`), gizlenmiş gizlilik politikası satırı
 * (`https://privacy.invalid/`) veya unutulmuş Google giriş yapılandırmasıyla
 * üretilmesi engellenir.
 */
object ProductionConfigGate {

    const val PLACEHOLDER_API_URL = "https://api.invalid/"
    const val PLACEHOLDER_PRIVACY_POLICY_URL = "https://privacy.invalid/"

    /**
     * Yapılandırma girdisini `local.properties` → ortam değişkeni sırasıyla çözer.
     *
     * `local.properties` içindeki boş veya yalnız boşluk içeren bir değer
     * (`api.url.production=`) tanımsız sayılır ve dolu ortam değişkenini gölgelemez.
     */
    fun resolveBuildInput(localProperty: String?, envValue: String?): String? =
        localProperty?.trim()?.takeIf { it.isNotBlank() }
            ?: envValue?.trim()?.takeIf { it.isNotBlank() }

    /**
     * Bir varyant için `BuildConfig.GOOGLE_WEB_CLIENT_ID` değerini çözer (issue #230).
     *
     * `-PsignInEnabled=false` yalnızca `release` varyantının istemci kimliğini
     * boşaltır (v1.0 kararı, issue #236); aynı Gradle çağrısında derlenebilecek
     * `debug` veya `staging` varyantlarının giriş yapılandırmasını etkilemez.
     */
    fun resolveGoogleWebClientId(
        buildType: String,
        signInEnabled: String?,
        configuredClientId: String,
    ): String {
        val disabledForRelease = buildType.equals("release", ignoreCase = true) &&
            signInEnabled?.trim()?.equals("false", ignoreCase = true) == true
        return if (disabledForRelease) "" else configuredClientId.trim()
    }

    /**
     * Üretim yapılandırma girdilerini doğrular.
     *
     * [requireProductionConfig] `false` iken hiçbir denetim yapılmaz (yerel
     * geliştirici ve R8 doğrulama akışı). `true` iken tüm eksikler tek seferde
     * toplanır ve ham gizli/URL değeri basılmadan anlaşılır bir mesajla
     * [IllegalArgumentException] fırlatılır.
     */
    fun validate(
        requireProductionConfig: Boolean,
        productionApiUrl: String,
        privacyPolicyUrl: String,
        signInEnabled: String?,
        googleWebClientId: String,
    ) {
        if (!requireProductionConfig) return

        val errors = mutableListOf<String>()

        urlValidationError(productionApiUrl)?.let { reason ->
            errors += "API_URL_PRODUCTION (veya local.properties'te api.url.production) " +
                "geçersiz: $reason. " +
                "Üretim sürümü sahte tarif (FakeRecipeRepository) ile üretilemez."
        }

        urlValidationError(privacyPolicyUrl)?.let { reason ->
            errors += "PRIVACY_POLICY_URL (veya local.properties'te privacy.policy.url) " +
                "geçersiz: $reason. " +
                "Üretim sürümünde gizlilik politikası bağlantısı eksik bırakılamaz."
        }

        when (signInEnabled?.trim()?.lowercase(Locale.ROOT)) {
            null, "" -> {
                errors += "Google ile giriş kararı belirtilmedi: `-PsignInEnabled=true` " +
                    "veya `-PsignInEnabled=false` verilmelidir (GOOGLE_WEB_CLIENT_ID'nin " +
                    "unutulması ile bilinçli kapatılması birbirinden ayrılır)."
            }

            "true" -> {
                if (googleWebClientId.isBlank()) {
                    errors += "signInEnabled=true verildi ama GOOGLE_WEB_CLIENT_ID " +
                        "(veya local.properties'te google.web.client.id) boş. " +
                        "Google ile giriş açıkken web istemci kimliği zorunludur."
                }
            }

            "false" -> {
                // Bilinçli olarak kapalı (ör. v1.0 kararı, issue #236): boş client ID geçerlidir.
            }

            else -> {
                errors += "signInEnabled özelliği geçersiz " +
                    "(beklenen: -PsignInEnabled=true veya -PsignInEnabled=false)."
            }
        }

        require(errors.isEmpty()) {
            "requireProductionConfig=true ama üretim yapılandırması eksik veya geçersiz " +
                "(issue #230):\n" +
                errors.joinToString(separator = "\n") { "  - $it" }
        }
    }

    /**
     * Üretim HTTPS adresini [URI] ile ayrıştırır; geçersizse ham değeri
     * sızdırmayan kısa bir neden döndürür.
     */
    private fun urlValidationError(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return "eksik veya boş"
        if (trimmed.any { it.isWhitespace() }) return "iç boşluk içeriyor"

        val uri = try {
            URI(trimmed)
        } catch (_: URISyntaxException) {
            return "ayrıştırılamayan URL"
        }

        if (uri.scheme?.equals("https", ignoreCase = true) != true) {
            return "https değil"
        }

        // `URI.host`, yetki bölümü yoksa (ör. `https:///yol`) veya geçersiz
        // konak karakteri içeriyorsa `null` döndürür.
        val rawHost = uri.host
        if (rawHost.isNullOrBlank()) {
            return "konak adı boş"
        }

        // FQDN sondaki noktaları kırpılıp küçük harfe çevrilir (RFC 2606):
        // `https://api.invalid.`, `https://privacy.invalid?v=1` veya
        // `https://localhost` kapıdan geçemez.
        val normalizedHost = rawHost.trimEnd('.').lowercase(Locale.ROOT)
        if (normalizedHost.isEmpty()) {
            return "konak adı boş"
        }
        if (normalizedHost == "invalid" || normalizedHost.endsWith(".invalid")) {
            return "yer tutucu .invalid alan adı"
        }
        if (normalizedHost == "localhost" || normalizedHost.endsWith(".localhost")) {
            return "yerel localhost alan adı"
        }
        return null
    }
}
