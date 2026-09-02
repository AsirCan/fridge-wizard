package com.fridgewizard.app.accessibility

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kapının kendi kapısı — metin yerleşimi kuralları (issue #15).
 *
 * `AdaptiveAuditSelfTest`'in kardeşi ve aynı gerekçeyle var: yeşil bir kapı iki
 * şey anlamına gelebilir, düzen sağlamdır ya da kapı hiçbir şey ölçmüyordur.
 * Bu deponun geçmişinde ikincisi gerçekten yaşandı — erişilebilirlik kapısı
 * LEGACY grafik modunda koşarken metin genişliklerini sıfır ölçüyor ve 14
 * ekranı yeşil geçiyordu (bkz. [ScreenA11yTest] sınıf açıklaması). Kasıtlı
 * olarak bozuk yerleşimler verilip kapının **kırmızıya döndüğü** doğrulanır.
 *
 * `@GraphicsMode(NATIVE)` burada da zorunludur: kurallar metnin gerçekten
 * dizilmesine dayanır.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr-rTR-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class A11yAuditSelfTest {

    /**
     * Yüksekliği sabitlenmiş bir kutuya sığmayan metin: ikinci satır çizimde
     * düşer, kullanıcı hiçbir işaret görmez. Tanıma ekranında bulunan kusurun
     * en kısa hâli.
     */
    @Test
    fun `sessiz kirpilma yakalanir`() {
        val violations = auditScreen {
            Box(modifier = Modifier.width(120.dp).height(20.dp)) {
                Text(text = "İki satıra sarılacak kadar uzun bir düğme etiketi")
            }
        }

        assertTrue(
            "Sabit yükseklikte kırpılan metin bildirilmedi. Bulunan: $violations",
            violations.any { it.rule == Rule.TEXT_TRUNCATED },
        )
    }

    /**
     * Aynı kurgu `TextOverflow.Ellipsis` ile: kırpılma vardır ama kullanıcı üç
     * nokta ile görür. Bilinçli tasarım kararı kapıyı kırmızıya döndürmemeli,
     * yoksa her kısaltılmış başlık için gürültü üretirdi.
     */
    @Test
    fun `uc nokta ile kisaltma bildirilmez`() {
        val violations = auditScreen {
            Box(modifier = Modifier.width(120.dp).height(20.dp)) {
                Text(
                    text = "İki satıra sarılacak kadar uzun bir düğme etiketi",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        assertTrue(
            "Ellipsis ile kısaltılan metin kusur sayıldı. Bulunan: $violations",
            violations.none { it.rule == Rule.TEXT_TRUNCATED },
        )
    }

    /**
     * Ağırlıksız bir kardeş satırın tamamını yiyor: ağırlıklı sütuna bir
     * karakterlik yer kalıyor ve kelime harf harf alt alta diziliyor. Tanıma
     * kartındaki ve tarif rozet satırındaki kusurun ortak biçimi.
     */
    @Test
    fun `kelime ortasindan sarilma yakalanir`() {
        val violations = auditScreen {
            Row(modifier = Modifier.width(200.dp)) {
                Text(text = "Patlıcan", modifier = Modifier.weight(1f))
                // `requiredWidth`: gelen kısıtı yok sayar, tıpkı ağırlıksız bir
                // kardeşin kendi doğal genişliğini önce alması gibi.
                Text(text = "rozet", modifier = Modifier.requiredWidth(200.dp))
            }
        }

        assertTrue(
            "Sıfır genişliğe ezilen sütun bildirilmedi. Bulunan: $violations",
            violations.any { it.rule == Rule.TEXT_MID_WORD_WRAP },
        )
    }

    /**
     * Sütun geniş, kelime uzun: kırılma kaçınılmazdır ve yerleşimin
     * düzeltebileceği bir şey yoktur. Kapı burada susmalı — susmasaydı
     * düzeltilemeyecek bir şey için kırmızıya dönerdi
     * (bkz. [A11yAudit.MIN_CHARS_PER_LINE]).
     */
    @Test
    fun `zorunlu kirilma bildirilmez`() {
        val violations = auditScreen {
            Text(
                text = "https://ornek.alan-adi/cok/uzun/bir/adres/parcasi/daha-da-uzun",
                modifier = Modifier.width(200.dp),
            )
        }

        assertTrue(
            "Geniş sütunda zorunlu kırılma kusur sayıldı. Bulunan: $violations",
            violations.none { it.rule == Rule.TEXT_MID_WORD_WRAP },
        )
    }

    /**
     * Sağlam bir yerleşim hiçbir metin kuralını tetiklememeli. Kapının yalnız
     * ısırdığını değil, gereksiz yere ısırmadığını da göstermek gerekir.
     */
    @Test
    fun `saglam yerlesim sessiz kalir`() {
        val violations = auditScreen {
            Box(modifier = Modifier.width(360.dp)) {
                Text(text = "Kısa ve rahat sığan bir etiket")
            }
        }

        assertTrue(
            "Sağlam yerleşimde metin ihlali bildirildi: $violations",
            violations.none {
                it.rule == Rule.TEXT_TRUNCATED || it.rule == Rule.TEXT_MID_WORD_WRAP
            },
        )
    }
}
