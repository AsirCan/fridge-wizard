package com.fridgewizard.app.security

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import com.fridgewizard.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * Ağ güvenliği yapılandırması kapısı (issue #37, ADR-0016).
 *
 * Dosya build zamanında üretiliyor (`app/build.gradle.kts` →
 * `GenerateNetworkSecurityConfig`); bu test **derlenmiş kaynağı** okur, üreteci
 * değil. Aradaki fark önemli: manifest bağlantısı kopsa ya da üretilen dizin
 * varyanta eklenmemiş olsa `R.xml.network_security_config` hiç derlenmez ve
 * test derleme aşamasında düşer.
 *
 * Koşulan varyant **debug**'dır: yani burada doğrulanan politika, QA mock
 * backend'i için açılan cleartext muafiyetinin dar kalmasıdır. Üretim pin-set'i
 * bu varyantta yoktur — onun denetimi build guardrail'lerinde
 * (`environmentPins`) ve [PinExpirationTest] içindedir.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NetworkSecurityConfigTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private data class DomainConfig(
        val cleartextPermitted: Boolean,
        val domains: List<String>,
        val pins: List<String>,
        val pinExpiration: String?,
    )

    private data class NetworkSecurityConfig(
        val baseCleartextPermitted: Boolean?,
        val domainConfigs: List<DomainConfig>,
    )

    /**
     * Kaynak XML'i ayrıştırır. `Resources.getXml` derlenmiş (binary) kaynağı
     * okur — yani testin gördüğü şey APK'ya giren şeydir, build dizinindeki
     * ara dosya değil.
     */
    private fun parse(): NetworkSecurityConfig {
        val parser = context.resources.getXml(R.xml.network_security_config)
        var baseCleartext: Boolean? = null
        val configs = mutableListOf<DomainConfig>()

        var currentCleartext = false
        var currentDomains = mutableListOf<String>()
        var currentPins = mutableListOf<String>()
        var currentExpiration: String? = null
        var inDomainConfig = false
        var pendingText: String? = null

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "base-config" -> baseCleartext = parser.cleartextAttribute()
                    "domain-config" -> {
                        inDomainConfig = true
                        currentCleartext = parser.cleartextAttribute() ?: false
                        currentDomains = mutableListOf()
                        currentPins = mutableListOf()
                        currentExpiration = null
                    }

                    "pin-set" -> currentExpiration = parser.getAttributeValue(null, "expiration")
                    "domain", "pin" -> pendingText = null
                }

                XmlPullParser.TEXT -> pendingText = parser.text?.trim()

                XmlPullParser.END_TAG -> when (parser.name) {
                    "domain" -> pendingText?.let(currentDomains::add)
                    "pin" -> pendingText?.let(currentPins::add)
                    "domain-config" -> if (inDomainConfig) {
                        configs += DomainConfig(currentCleartext, currentDomains, currentPins, currentExpiration)
                        inDomainConfig = false
                    }
                }
            }
        }
        return NetworkSecurityConfig(baseCleartext, configs)
    }

    /**
     * NSC nitelikleri **ad alanısız** yazılır — manifest'in aksine `android:`
     * öneki almazlar. İlk koşuda bu fark testi sessizce boş sonuçla geçirdi
     * (nitelik null döndü, politika "kapalı" sanıldı).
     */
    private fun XmlPullParser.cleartextAttribute(): Boolean? =
        getAttributeValue(null, "cleartextTrafficPermitted")?.toBooleanStrictOrNull()

    /**
     * Cleartext yasağı artık manifest'te değil bu dosyada (issue #37): tek
     * doğruluk kaynağı olması istendi. Kapı, birinin base-config'i "geçici
     * olarak" açıp geri kapatmayı unutmasını yakalar.
     */
    @Test
    fun `cleartext varsayilan olarak kapalidir`() {
        assertEquals(false, parse().baseCleartextPermitted)
    }

    /**
     * QA mock backend muafiyeti dar olmalı. Buradaki gerçek risk bir alan adı
     * jokerinin (`*.example.com` ya da `includeSubdomains`) sessizce girmesi:
     * o durumda debug APK'sı üretim adresiyle de cleartext konuşabilirdi.
     */
    @Test
    fun `cleartext muafiyeti yalniz yerel konaklara verilir`() {
        val cleartextDomains = parse().domainConfigs
            .filter { it.cleartextPermitted }
            .flatMap { it.domains }

        assertEquals(listOf("localhost", "127.0.0.1"), cleartextDomains)
    }

    /** Pin-set yazıldıysa yedek pin ve son kullanma tarihi olmadan yazılmamalı. */
    @Test
    fun `pin-set yazildiysa yedek pin ve son kullanma tarihi tasir`() {
        parse().domainConfigs.filter { it.pins.isNotEmpty() }.forEach { config ->
            assertTrue(
                "pin-set en az iki pin taşımalı (biri çevrimdışı yedek): ${config.domains}",
                config.pins.size >= 2,
            )
            assertFalse(
                "pin-set son kullanma tarihi taşımalı: ${config.domains}",
                config.pinExpiration.isNullOrBlank(),
            )
        }
    }

    /**
     * Debug varyantında pin-set **beklenmez**: QA mock'u cleartext HTTP
     * konuşur, pinlenecek bir TLS oturumu yoktur. Test bunu belgelemek için
     * var — yeşil olması "pinleme çalışıyor" demek değildir, o kanıt
     * [com.fridgewizard.app.data.remote.CertificatePinningTest] içindedir.
     */
    @Test
    fun `debug varyantinda pin-set bulunmaz`() {
        assertTrue(parse().domainConfigs.all { it.pins.isEmpty() })
    }
}
