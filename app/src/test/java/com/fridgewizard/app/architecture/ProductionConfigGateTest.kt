package com.fridgewizard.app.architecture

import com.fridgewizard.buildlogic.ProductionConfigGate
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Üretim derlemesi yapılandırma kapısının (`-PrequireProductionConfig`,
 * `-PsignInEnabled`) birim ve iş akışı tutarlılık testleri (issue #230).
 *
 * ## Kapının doğduğu kusur
 *
 * `release.yml`, imzalı AAB üretirken `API_URL_PRODUCTION` boş geldiğinde
 * `https://api.invalid/` yer tutucusuna düşüp sahte tarifli (`FakeRecipeRepository`)
 * paket üretiyor; `PRIVACY_POLICY_URL` ve `GOOGLE_WEB_CLIENT_ID` girdilerini ise
 * hiç geçirmiyordu. Sonuç: CI yeşil, AAB imzalı ama ürün sahte veriyle ve
 * gizlilik politikası bağlantısı olmadan çıkıyor.
 *
 * Bu test iki katmanı birlikte denetler:
 * 1. `build-logic` içindeki saf [ProductionConfigGate.validate] fonksiyonunun
 *    bayrak ve girdi kombinasyonları.
 * 2. `app/build.gradle.kts` ile `.github/workflows/release.yml` dosyalarının bu
 *    kapıyı ve üç üretim girdisini gerçekten bağladığı (`ToolchainVersionConsistencyTest`
 *    ve `BackendDeploySecretCoverageTest` kalıbı).
 */
class ProductionConfigGateTest {

    private val repoRoot = File("..")

    private val releaseWorkflow: String by lazy {
        read(".github/workflows/release.yml").replace("\r\n", "\n")
    }

    private val appBuildScript: String by lazy {
        read("app/build.gradle.kts").replace("\r\n", "\n")
    }

    private val releaseBuildStep: String by lazy {
        val start = releaseWorkflow.indexOf(RELEASE_BUILD_STEP_ANCHOR)
        assertTrue(
            "release.yml içinde '$RELEASE_BUILD_STEP_ANCHOR' adımı bulunamadı. " +
                "Adım adı değiştiyse bu kapıdaki çapa da güncellenmeli.",
            start >= 0,
        )
        val end = releaseWorkflow.indexOf(CLEANUP_STEP_ANCHOR, start)
        assertTrue(
            "release.yml içinde '$CLEANUP_STEP_ANCHOR' adımı bulunamadı.",
            end > start,
        )
        releaseWorkflow.substring(start, end)
    }

    @Test
    fun `bayrak kapaliyken yer tutucu adresler ve bos girdiler gecerlidir`() {
        // Kabul ölçütü 3: Bayrak kapalıyken yerel `assembleRelease` (R8 doğrulaması)
        // ve nightly `release-build` hiçbir üretim sırrı olmadan çalışabilmeli.
        ProductionConfigGate.validate(
            requireProductionConfig = false,
            productionApiUrl = ProductionConfigGate.PLACEHOLDER_API_URL,
            privacyPolicyUrl = ProductionConfigGate.PLACEHOLDER_PRIVACY_POLICY_URL,
            signInEnabled = null,
            googleWebClientId = "",
        )
    }

    @Test
    fun `bayrak acikken API_URL_PRODUCTION bos veya yer tutucuysa anlasilir hatayla duser`() {
        // Kabul ölçütü 1 + inceleme bulgusu #1: boş, .invalid (FQDN sondaki
        // nokta ve sorgu/parça dahil), localhost, iç boşluk, ayrıştırılamayan
        // URI ve http adresleri ayrı ayrı reddedilir.
        val invalidUrls = listOf(
            "" to "eksik veya boş",
            "   " to "eksik veya boş",
            ProductionConfigGate.PLACEHOLDER_API_URL to "yer tutucu .invalid alan adı",
            "https://api.invalid" to "yer tutucu .invalid alan adı",
            "https://api.invalid." to "yer tutucu .invalid alan adı",
            "https://api.invalid./" to "yer tutucu .invalid alan adı",
            "https://api.invalid?v=1" to "yer tutucu .invalid alan adı",
            "https://api.invalid#bolum" to "yer tutucu .invalid alan adı",
            "https://API.INVALID/" to "yer tutucu .invalid alan adı",
            "https://invalid" to "yer tutucu .invalid alan adı",
            "https://invalid." to "yer tutucu .invalid alan adı",
            "https://staging.invalid/v1/" to "yer tutucu .invalid alan adı",
            "https://localhost" to "yerel localhost alan adı",
            "https://localhost/" to "yerel localhost alan adı",
            "https://localhost." to "yerel localhost alan adı",
            "https://api.localhost/" to "yerel localhost alan adı",
            "http://api.fridgewizard.com/" to "https değil",
            "http://user:pass@host" to "https değil",
            "https://api.fridgewizard.com/ v1" to "iç boşluk",
            "https://[bozuk" to "ayrıştırılamayan URL",
            "https:///" to "konak adı boş",
            "https://." to "konak adı boş",
        )

        invalidUrls.forEach { (invalidApiUrl, expectedReason) ->
            val error = assertValidationFails(
                productionApiUrl = invalidApiUrl,
                privacyPolicyUrl = VALID_PRIVACY_URL,
                signInEnabled = "false",
                googleWebClientId = "",
            )
            assertTrue(
                "Hata mesajı API_URL_PRODUCTION girdisini adıyla belirtmeli ('$invalidApiUrl'): $error",
                error.contains("API_URL_PRODUCTION") && error.contains("api.url.production"),
            )
            assertTrue(
                "Hata mesajı '$expectedReason' nedenini belirtmeli ('$invalidApiUrl'): $error",
                error.contains(expectedReason),
            )
        }
    }

    @Test
    fun `bayrak acikken PRIVACY_POLICY_URL bos veya yer tutucuysa anlasilir hatayla duser`() {
        // Kabul ölçütü 2 + inceleme bulgusu #1: boş, .invalid (FQDN sondaki
        // nokta, ?v=1, #parça dahil), localhost, iç boşluk, ayrıştırılamayan
        // URI ve http adresleri ayrı ayrı reddedilir.
        val invalidUrls = listOf(
            "" to "eksik veya boş",
            "   " to "eksik veya boş",
            ProductionConfigGate.PLACEHOLDER_PRIVACY_POLICY_URL to "yer tutucu .invalid alan adı",
            "https://privacy.invalid" to "yer tutucu .invalid alan adı",
            "https://privacy.invalid." to "yer tutucu .invalid alan adı",
            "https://privacy.invalid?v=1" to "yer tutucu .invalid alan adı",
            "https://privacy.invalid#gizlilik" to "yer tutucu .invalid alan adı",
            "https://PRIVACY.INVALID/tr" to "yer tutucu .invalid alan adı",
            "https://invalid." to "yer tutucu .invalid alan adı",
            "https://localhost" to "yerel localhost alan adı",
            "https://localhost/privacy" to "yerel localhost alan adı",
            "https://localhost." to "yerel localhost alan adı",
            "http://fridgewizard.com/privacy" to "https değil",
            "http://user:pass@host" to "https değil",
            "https://fridgewizard.com/gizlilik politikasi" to "iç boşluk",
            "https://[bozuk" to "ayrıştırılamayan URL",
            "https:///privacy" to "konak adı boş",
            "https://." to "konak adı boş",
        )

        invalidUrls.forEach { (invalidPrivacyUrl, expectedReason) ->
            val error = assertValidationFails(
                productionApiUrl = VALID_API_URL,
                privacyPolicyUrl = invalidPrivacyUrl,
                signInEnabled = "false",
                googleWebClientId = "",
            )
            assertTrue(
                "Hata mesajı PRIVACY_POLICY_URL girdisini adıyla belirtmeli ('$invalidPrivacyUrl'): $error",
                error.contains("PRIVACY_POLICY_URL") && error.contains("privacy.policy.url"),
            )
            assertTrue(
                "Hata mesajı '$expectedReason' nedenini belirtmeli ('$invalidPrivacyUrl'): $error",
                error.contains(expectedReason),
            )
        }
    }

    @Test
    fun `hata mesajlari ham URL veya gizli degeri basmaz`() {
        val secretSamples = listOf(
            "http://kullanici:cok-gizli-parola@api.ornek.com" to "cok-gizli-parola",
            "https://gizli-alt-alan.invalid." to "gizli-alt-alan",
            "https://api.fridgewizard.com/gizli yol" to "gizli yol",
            "sk-live-gizli-anahtar-12345" to "sk-live-gizli-anahtar-12345",
        )

        secretSamples.forEach { (rawInput, secretFragment) ->
            val apiError = assertValidationFails(
                productionApiUrl = rawInput,
                privacyPolicyUrl = VALID_PRIVACY_URL,
                signInEnabled = "false",
                googleWebClientId = "",
            )
            assertFalse(
                "API hata mesajı ham değeri sızdırmamalı: $apiError",
                apiError.contains(secretFragment),
            )

            val privacyError = assertValidationFails(
                productionApiUrl = VALID_API_URL,
                privacyPolicyUrl = rawInput,
                signInEnabled = "false",
                googleWebClientId = "",
            )
            assertFalse(
                "Gizlilik politikası hata mesajı ham değeri sızdırmamalı: $privacyError",
                privacyError.contains(secretFragment),
            )
        }
    }

    @Test
    fun `signInEnabled false yalniz release varyantinin client ID sini bosaltir`() {
        val configuredId = "1234567890-abcdef.apps.googleusercontent.com"

        assertEquals(
            "",
            ProductionConfigGate.resolveGoogleWebClientId(
                buildType = "release",
                signInEnabled = "false",
                configuredClientId = configuredId,
            ),
        )
        assertEquals(
            "",
            ProductionConfigGate.resolveGoogleWebClientId(
                buildType = "release",
                signInEnabled = " FALSE ",
                configuredClientId = configuredId,
            ),
        )
        assertEquals(
            configuredId,
            ProductionConfigGate.resolveGoogleWebClientId(
                buildType = "debug",
                signInEnabled = "false",
                configuredClientId = configuredId,
            ),
        )
        assertEquals(
            configuredId,
            ProductionConfigGate.resolveGoogleWebClientId(
                buildType = "staging",
                signInEnabled = "false",
                configuredClientId = configuredId,
            ),
        )
        assertEquals(
            configuredId,
            ProductionConfigGate.resolveGoogleWebClientId(
                buildType = "release",
                signInEnabled = "true",
                configuredClientId = configuredId,
            ),
        )
        assertEquals(
            configuredId,
            ProductionConfigGate.resolveGoogleWebClientId(
                buildType = "release",
                signInEnabled = null,
                configuredClientId = configuredId,
            ),
        )
    }

    @Test
    fun `buildInput yerelde bos deger varken ortam degiskenini golgelemez`() {
        // Öncelik sırası korunur: ikisi de doluyken local.properties kazanır.
        assertEquals(
            "https://local.ornek.com/",
            ProductionConfigGate.resolveBuildInput(
                localProperty = "  https://local.ornek.com/  ",
                envValue = "https://env.ornek.com/",
            ),
        )
        // Boş ya da yalnız boşluk içeren local.properties satırı tanımsız sayılır.
        assertEquals(
            "https://env.ornek.com/",
            ProductionConfigGate.resolveBuildInput(
                localProperty = "",
                envValue = "https://env.ornek.com/",
            ),
        )
        assertEquals(
            "https://env.ornek.com/",
            ProductionConfigGate.resolveBuildInput(
                localProperty = "   ",
                envValue = "  https://env.ornek.com/  ",
            ),
        )
        assertEquals(
            "https://env.ornek.com/",
            ProductionConfigGate.resolveBuildInput(
                localProperty = null,
                envValue = "https://env.ornek.com/",
            ),
        )
        assertNull(
            ProductionConfigGate.resolveBuildInput(
                localProperty = "",
                envValue = "   ",
            ),
        )
    }

    @Test
    fun `bayrak acikken signInEnabled verilmemisse veya gecersizse derleme duser`() {
        listOf(null, "", "   ", "yes", "1", "disabled").forEach { rawFlag ->
            val error = assertValidationFails(
                productionApiUrl = VALID_API_URL,
                privacyPolicyUrl = VALID_PRIVACY_URL,
                signInEnabled = rawFlag,
                googleWebClientId = "",
            )
            assertTrue(
                "Hata mesajı signInEnabled karar girdisini belirtmeli ('$rawFlag'): $error",
                error.contains("signInEnabled"),
            )
        }
    }

    @Test
    fun `bayrak acikken signInEnabled false ise bos GOOGLE_WEB_CLIENT_ID gecerlidir`() {
        // v1.0 kararı (issue #236): Google ile giriş bilinçli olarak kapalıyken
        // boş client ID geçerlidir.
        ProductionConfigGate.validate(
            requireProductionConfig = true,
            productionApiUrl = VALID_API_URL,
            privacyPolicyUrl = VALID_PRIVACY_URL,
            signInEnabled = "false",
            googleWebClientId = "",
        )
    }

    @Test
    fun `bayrak acikken signInEnabled true ise GOOGLE_WEB_CLIENT_ID zorunludur`() {
        val error = assertValidationFails(
            productionApiUrl = VALID_API_URL,
            privacyPolicyUrl = VALID_PRIVACY_URL,
            signInEnabled = "true",
            googleWebClientId = "   ",
        )
        assertTrue(
            "Hata mesajı GOOGLE_WEB_CLIENT_ID zorunluluğunu belirtmeli: $error",
            error.contains("GOOGLE_WEB_CLIENT_ID") && error.contains("google.web.client.id"),
        )

        // Client ID verildiğinde doğrulama geçer.
        ProductionConfigGate.validate(
            requireProductionConfig = true,
            productionApiUrl = VALID_API_URL,
            privacyPolicyUrl = VALID_PRIVACY_URL,
            signInEnabled = "true",
            googleWebClientId = "1234567890-abcdef.apps.googleusercontent.com",
        )
    }

    @Test
    fun `birden fazla girdi eksikken tum eksikler tek hata mesajinda raporlanir`() {
        val error = assertValidationFails(
            productionApiUrl = ProductionConfigGate.PLACEHOLDER_API_URL,
            privacyPolicyUrl = ProductionConfigGate.PLACEHOLDER_PRIVACY_POLICY_URL,
            signInEnabled = null,
            googleWebClientId = "",
        )
        assertTrue("API_URL_PRODUCTION raporda olmalı: $error", error.contains("API_URL_PRODUCTION"))
        assertTrue("PRIVACY_POLICY_URL raporda olmalı: $error", error.contains("PRIVACY_POLICY_URL"))
        assertTrue("signInEnabled raporda olmalı: $error", error.contains("signInEnabled"))
    }

    @Test
    fun `tarayici bozulmadi`() {
        assertTrue(
            "release.yml üretim adımı okunamadı",
            releaseBuildStep.contains("bundleRelease"),
        )
        assertTrue(
            "app/build.gradle.kts okunamadı",
            appBuildScript.contains("namespace = \"com.fridgewizard.app\""),
        )
    }

    @Test
    fun `release workflow uc uretim girdisini de gecirir ve bayraklari acar`() {
        // Kabul ölçütü 4: release.yml üç girdiyi de geçiriyor ve bayrağı açıyor.
        val requiredSecrets = listOf(
            "API_URL_PRODUCTION" to "secrets.API_URL_PRODUCTION",
            "PRIVACY_POLICY_URL" to "secrets.PRIVACY_POLICY_URL",
            "GOOGLE_WEB_CLIENT_ID" to "secrets.GOOGLE_WEB_CLIENT_ID",
        )
        requiredSecrets.forEach { (envName, secretRef) ->
            assertTrue(
                "release.yml derleme adımında '$envName: \${{ $secretRef }}' eksik (issue #230).",
                releaseBuildStep.contains(envName) && releaseBuildStep.contains(secretRef),
            )
        }

        val requiredFlags = listOf(
            "-PrequireReleaseSigning=true",
            "-PrequireProductionConfig=true",
            "-PsignInEnabled=false",
        )
        requiredFlags.forEach { flag ->
            assertTrue(
                "release.yml derleme komutunda '$flag' bayrağı açık olmalı (issue #230).",
                releaseBuildStep.contains(flag),
            )
        }

        assertFalse(
            "release.yml içindeki eski 'yer tutucusuna düşer ve ağa çıkmayan bir sürüm üretir' " +
                "yorumu güncellenmeli (issue #230 madde 4).",
            releaseBuildStep.contains("ağa çıkmayan bir sürüm üretir"),
        )
    }

    @Test
    fun `app build betigi uretim yapilandirma kapisini yapilandirma asamasinda cagirir`() {
        assertTrue(
            "app/build.gradle.kts 'requireProductionConfig' Gradle özelliğini okumalı.",
            appBuildScript.contains("""providers.gradleProperty("requireProductionConfig")"""),
        )
        assertTrue(
            "app/build.gradle.kts 'signInEnabled' Gradle özelliğini okumalı.",
            appBuildScript.contains("""providers.gradleProperty("signInEnabled")"""),
        )
        assertTrue(
            "app/build.gradle.kts ProductionConfigGate.validate(...) çağrısını içermeli.",
            appBuildScript.contains("ProductionConfigGate.validate("),
        )
        assertTrue(
            "app/build.gradle.kts buildInput için ProductionConfigGate.resolveBuildInput kullanmalı.",
            appBuildScript.contains("ProductionConfigGate.resolveBuildInput("),
        )
        assertTrue(
            "app/build.gradle.kts GOOGLE_WEB_CLIENT_ID için ProductionConfigGate.resolveGoogleWebClientId kullanmalı.",
            appBuildScript.contains("ProductionConfigGate.resolveGoogleWebClientId("),
        )
        assertFalse(
            "app/build.gradle.kts URL hata mesajlarında ham \$raw değerini basmamalı.",
            appBuildScript.contains("https:// ile başlamalı: \$raw"),
        )
        assertFalse(
            "app/build.gradle.kts URL hata mesajlarında ham \$normalized değerini basmamalı.",
            appBuildScript.contains("cleartext release'te kapalıdır): \$normalized"),
        )
    }

    private fun assertValidationFails(
        productionApiUrl: String,
        privacyPolicyUrl: String,
        signInEnabled: String?,
        googleWebClientId: String,
    ): String {
        try {
            ProductionConfigGate.validate(
                requireProductionConfig = true,
                productionApiUrl = productionApiUrl,
                privacyPolicyUrl = privacyPolicyUrl,
                signInEnabled = signInEnabled,
                googleWebClientId = googleWebClientId,
            )
            fail(
                "Doğrulamanın kırılması bekleniyordu " +
                    "(api=$productionApiUrl, privacy=$privacyPolicyUrl, signIn=$signInEnabled, clientId=$googleWebClientId)",
            )
            return ""
        } catch (e: IllegalArgumentException) {
            return e.message.orEmpty()
        }
    }

    private fun read(path: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("dosya bulunamadı: ${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private companion object {
        const val VALID_API_URL = "https://api.fridgewizard.com/"
        const val VALID_PRIVACY_URL = "https://fridgewizard.com/privacy"

        const val RELEASE_BUILD_STEP_ANCHOR = "- name: İmzalı release AAB + APK üret"
        const val CLEANUP_STEP_ANCHOR = "- name: Keystore'u temizle"
    }
}
