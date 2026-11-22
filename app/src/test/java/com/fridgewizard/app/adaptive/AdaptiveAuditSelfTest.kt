package com.fridgewizard.app.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kapının kendi kapısı (issue #26, ADR-0015 Karar 5).
 *
 * [AdaptiveLayoutTest] ilk koşusunda 14 ekranın 13'ü yeşildi. Yeşil bir kapı
 * iki şey anlamına gelebilir: düzen sağlam ya da kapı hiçbir şey ölçmüyor. Bu
 * testler ikinci ihtimali kapatır — kasıtlı olarak bozuk düzenler verilir ve
 * kapının **kırmızıya döndüğü** doğrulanır.
 *
 * Bir kuralın gerçekten ısırdığını gösteremiyorsak o kural kapıda durmamalı:
 * dokunma hedefi kuralı tam olarak bu yüzden elendi (bkz. [AdaptiveAudit]).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveAuditSelfTest {

    /**
     * `requiredWidth` bilinçli: sıradan `width` gelen kısıtlara sıkıştırılır ve
     * hiçbir zaman kırpılmaz. Gerçek hayattaki karşılığı, ebeveyninden geniş
     * bir `Row`'un çocuklarının sağa doğru yerleştirilmesidir — burada aynı
     * sonuç en kısa yoldan üretiliyor.
     */
    @Test
    fun `yatay kirpilma yakalanir`() {
        val violations = auditAdaptive(topLevel = false) {
            // Matristeki en geniş pencere 1280dp; 4000dp hepsinde kırpılır.
            Box(
                modifier = Modifier
                    .requiredWidth(4000.dp)
                    .height(40.dp)
                    .testTag("kirpilan_kutu"),
            )
        }

        val profiles = violations
            .filter { it.rule == AdaptiveRule.HORIZONTAL_CLIP }
            .map { it.profile }
            .toSet()
        assertEquals(
            "Yatay kırpılma her pencerede yakalanmalıydı. Bulunan: $violations",
            AdaptiveMatrix.PROFILES.map { it.label }.toSet(),
            profiles,
        )
    }

    /**
     * İçerik panosu olmadan metin 10" tablette pencere genişliğine yayılır.
     * Burada pano bilerek atlanamadığı için taşma `requiredWidth` ile taklit
     * ediliyor: kural metin taşıyan düğümün **ölçülen genişliğine** bakar.
     */
    @Test
    fun `okunmayacak genislik yakalanir`() {
        val violations = auditAdaptive(topLevel = false) {
            Text(
                text = "Okunabilir genişliğin üstüne taşan uzun bir metin satırı.",
                modifier = Modifier.requiredWidth(1000.dp).testTag("genis_metin"),
            )
        }

        assertTrue(
            "1000dp genişliğindeki metin okunabilirlik kuralını tetiklemedi. Bulunan: $violations",
            violations.any { it.rule == AdaptiveRule.CONTENT_TOO_WIDE && it.node == "genis_metin" },
        )
    }

    @Test
    fun `kaybolan eylem yakalanir`() {
        val violations = auditAdaptive(
            requiredTags = listOf("hic_bestelenmeyen_etiket"),
            topLevel = false,
        ) {
            Text(text = "boş ekran")
        }

        assertEquals(
            "Var olmayan etiket her pencerede eksik bildirilmeliydi. Bulunan: $violations",
            AdaptiveMatrix.PROFILES.size,
            violations.count { it.rule == AdaptiveRule.MISSING_ACTION },
        )
    }

    @Test
    fun `birlesik kapsayici icindeki supportingText etiketi bestelenmis sayilir`() {
        val violations = auditAdaptive(
            requiredTags = listOf("yorum_alani", "yorum_sayaci"),
            topLevel = false,
        ) {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                supportingText = {
                    Text(
                        text = "0 / 500",
                        modifier = Modifier.testTag("yorum_sayaci"),
                    )
                },
                modifier = Modifier.testTag("yorum_alani"),
            )
        }

        assertTrue(
            "Birleştirilmiş supportingText etiketi eksik bildirilmemeliydi. Bulunan: $violations",
            violations.none { it.rule == AdaptiveRule.MISSING_ACTION },
        )
    }

    /**
     * Ölçüm zemini: kök her profilde gerçekten pencere boyutunda olmalı.
     * Değilse "taşma yok" sonucu hiçbir şey ifade etmez (bkz. [AdaptiveRule.WINDOW]).
     */
    @Test
    fun `olcum zemini dogru`() {
        val violations = auditAdaptive(topLevel = false) {
            Text(text = "ölçüm")
        }

        assertTrue(
            "Kök pencere boyutunda değil: ${violations.filter { it.rule == AdaptiveRule.WINDOW }}",
            violations.none { it.rule == AdaptiveRule.WINDOW },
        )
    }
}
