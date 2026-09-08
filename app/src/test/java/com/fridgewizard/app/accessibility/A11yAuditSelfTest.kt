package com.fridgewizard.app.accessibility

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
     * Aynı adı taşıyan iki düğme: her biri tek başına kusursuz, ikisi bir arada
     * TalkBack kullanıcısı için ayırt edilemez.
     *
     * Bu kural mevcut 14 ekranın hiçbirinde ihlal bulmuyor — depo bugün bunu
     * doğru yapıyor (`SavedRecipesScreen`'deki silme düğmesi adını tarif
     * başlığıyla üretiyor). Kuralın **ısırabildiği** bu yüzden ayrıca
     * gösterilmek zorunda: hiçbir zaman kırmızıya dönmediği gösterilmemiş bir
     * kural, yeşil olduğunda hiçbir şey söylemez (bkz. `AdaptiveAudit`'te
     * elenen dokunma hedefi kuralı).
     */
    @Test
    fun `yinelenen erisilebilir ad yakalanir`() {
        val violations = auditScreen {
            Column {
                Button(onClick = {}) { Text(text = "Sil") }
                Button(onClick = {}) { Text(text = "Sil") }
            }
        }

        assertTrue(
            "Aynı adı taşıyan iki düğme bildirilmedi. Bulunan: $violations",
            violations.any { it.rule == Rule.DUPLICATE_NAME && it.node == "Sil" },
        )
    }

    /**
     * Etiketsiz ama **dolu** bir giriş alanı yakalanmalı.
     *
     * Bu kuralın var olma sebebi [Rule.NAME]'in kör noktası: erişilebilir ad
     * hesabına `EditableText` de giriyor, yani etiketsiz bir alan içine bir şey
     * yazıldığı **anda** adlı sayılıyor. Boş hâlde kapı ötüyor, dolu hâlde
     * susuyordu — oysa TalkBack kullanıcısının alanın ne işe yaradığını en çok
     * içi doluyken bilmesi gerekir.
     *
     * Kusur gerçek bir ekranda bulundu: içe aktarma önizlemesindeki malzeme
     * satırı alanı (issue #150). TalkBack *"3 adet kabak, düzenleme kutusu"*
     * diyordu ve metnin düzeltilebilir bir **malzeme satırı** olduğunu hiç
     * söylemiyordu. Kapı o gün 24 ekranı yeşil geçmişti.
     */
    @Test
    fun `etiketsiz dolu giris alani yakalanir`() {
        val violations = auditScreen {
            OutlinedTextField(value = "3 adet kabak", onValueChange = {})
        }

        assertTrue(
            "Etiketsiz dolu giriş alanı bildirilmedi. Bulunan: $violations",
            violations.any { it.rule == Rule.FIELD_NAMED_BY_CONTENT },
        )
    }

    /** `label` taşıyan alan kusursuz: ad etiketten geliyor, içerikten değil. */
    @Test
    fun `etiketli alan bildirilmez`() {
        val violations = auditScreen {
            OutlinedTextField(
                value = "3 adet kabak",
                onValueChange = {},
                label = { Text(text = "Malzeme satırı") },
            )
        }

        assertTrue(
            "Etiketli alan kusur sayıldı. Bulunan: $violations",
            violations.none { it.rule == Rule.FIELD_NAMED_BY_CONTENT },
        )
    }

    /**
     * `contentDescription` de geçerli bir etiket: görsel bir etiket
     * istemeyen tasarımlarda tek yol o.
     */
    @Test
    fun `contentDescription tasiyan alan bildirilmez`() {
        val violations = auditScreen {
            OutlinedTextField(
                value = "3 adet kabak",
                onValueChange = {},
                modifier = Modifier.semantics { contentDescription = "Malzeme satırı" },
            )
        }

        assertTrue(
            "contentDescription taşıyan alan kusur sayıldı. Bulunan: $violations",
            violations.none { it.rule == Rule.FIELD_NAMED_BY_CONTENT },
        )
    }

    /**
     * **Boş** etiketsiz alan bu kural tarafından bildirilmez — çünkü onu
     * [Rule.NAME] zaten yakalıyor. İki kuralın aynı düğüm için birden ötmesi,
     * rapordaki ihlal sayısını gerçek kusur sayısından koparırdı.
     */
    @Test
    fun `bos alan bu kuralla degil NAME ile bildirilir`() {
        val violations = auditScreen {
            OutlinedTextField(value = "", onValueChange = {})
        }

        assertTrue(
            "Boş alan bu kuralla da bildirildi; çift sayım. Bulunan: $violations",
            violations.none { it.rule == Rule.FIELD_NAMED_BY_CONTENT },
        )
        assertTrue(
            "Boş etiketsiz alan hiçbir kuralla bildirilmedi. Bulunan: $violations",
            violations.any { it.rule == Rule.NAME },
        )
    }

    /**
     * Tekrar eden **metin** kusur değil: yalnız etkileşimli düğümler denetlenir.
     * Aynı başlık iki kartta geçebilir ve TalkBack onu okur geçer; ayırt etmesi
     * gereken bir eylem yoktur.
     */
    @Test
    fun `etkilesimsiz tekrar bildirilmez`() {
        val violations = auditScreen {
            Column {
                Text(text = "Malzemeler")
                Text(text = "Malzemeler")
                Button(onClick = {}) { Text(text = "Ekle") }
            }
        }

        assertTrue(
            "Etkileşimsiz metin tekrarı kusur sayıldı. Bulunan: $violations",
            violations.none { it.rule == Rule.DUPLICATE_NAME },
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
