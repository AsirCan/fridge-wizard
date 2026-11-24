package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Süreç ölümünde korunacak durumun **karara bağlandığını** denetler
 * (issue #16, ADR-0014).
 *
 * Bu kapı da somut bir kazadan doğdu — ve kaza iki kez oldu.
 *
 * Issue #16'nın bulgusu tek cümleydi: *hiçbir ViewModel `SavedStateHandle`
 * kullanmıyordu*, yani arka planda öldürülen bir süreçte kullanıcının yazdığı
 * her şey sessizce yok oluyordu. Dört ekran düzeltildi. Sonra kiler eklendi
 * (issue #21) ve **aynı kusuru aynen tekrarladı**: `PantryViewModel` ad,
 * miktar, birim ve son kullanma tarihi taslaklarını tutuyor, hiçbirini
 * korumuyordu.
 *
 * Aynı sessiz başarısızlık biçimi `UserDataDeletionCoverageTest`'inkiyle
 * birebir: yeni bir ekran eklenir, kendi testleri yeşildir, **karar verilmesi
 * unutulur** ve hiçbir kapı bunu görmez. Kiler her iki listeye de aynı yoldan
 * girmeyi başardı.
 *
 * `CONTRIBUTING.md` bunu zaten istiyordu — *"Yeni bir ekran/ViewModel
 * eklendiyse: süreç ölümünde hangi alanın korunacağı kararlaştırıldı"* — ama
 * bir kontrol listesi maddesi olarak. Atlanan da tam olarak oydu.
 *
 * **Kural:** `presentation` altındaki her ViewModel ya `SavedStateHandle`
 * kullanır ya da [EXEMPT] listesinde **gerekçesiyle** yer alır. Kapı gerekçenin
 * doğruluğunu denetleyemez; denetlediği şey kararın **verilmiş** olması.
 */
class ProcessDeathCoverageTest {

    private val repoRoot = File("..")

    private val presentationDir =
        repoRoot.resolve("app/src/main/java/com/fridgewizard/app/presentation")

    private val viewModels: List<File> by lazy {
        assertTrue("presentation dizini yok: ${presentationDir.absolutePath}", presentationDir.isDirectory)
        presentationDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith("ViewModel.kt") }
            .sortedBy { it.name }
            .toList()
    }

    @Test
    fun `tarayici bozulmadi`() {
        // Ayrıştırıcı bozulursa aşağıdaki test boş listeyle yeşil kalırdı.
        assertTrue(
            "Hiç ViewModel bulunamadı; tarama deseni değişmiş olabilir.",
            viewModels.size >= 10,
        )
        assertTrue(
            "PantryViewModel taranan listede olmalı: ${viewModels.map { it.name }}",
            viewModels.any { it.name == "PantryViewModel.kt" },
        )
    }

    @Test
    fun `her ViewModel ya durumunu koruyor ya da gerekcesiyle muaf`() {
        val undecided = viewModels
            .filterNot { it.readText().contains(SAVE_HOOK) }
            .map { it.nameWithoutExtension }
            .filterNot { it in EXEMPT }

        assertEquals(
            "Şu ViewModel'ler süreç ölümünde ne olacağına dair bir karar taşımıyor: " +
                "$undecided.\nYa SavedStateHandle ile korunacak alan yazılmalı " +
                "(bkz. IngredientsViewModel, PantryViewModel) ya da bu testteki " +
                "EXEMPT listesine gerekçesiyle eklenmeli (ADR-0014, issue #16).",
            emptyList<String>(),
            undecided,
        )
    }

    /**
     * Muafiyet listesi **daralmalı, genişlememeli**. Listede olup artık var
     * olmayan bir ViewModel, gerekçesi unutulmuş ölü bir satırdır; kapının
     * kendi bakımını da denetlemesi gerekir.
     */
    @Test
    fun `muafiyet listesinde olmayan ViewModel yok`() {
        val known = viewModels.map { it.nameWithoutExtension }.toSet()
        val stale = EXEMPT.keys.filterNot { it in known }

        assertEquals(
            "Muafiyet listesinde artık var olmayan ViewModel'ler var: $stale. " +
                "Satır silinmeli.",
            emptyList<String>(),
            stale,
        )
    }

    /**
     * Muafiyet listesi **yalnız gerçekten muaf olanları** taşımalı.
     *
     * Durumunu koruyan bir ViewModel listede kalırsa satır iki yönden birden
     * yanlış olur: hiçbir işe yaramaz (kapı onu zaten muaf saymaz) ve okuyana
     * *"bu ekranda korunacak bir şey yok"* der — oysa korunuyor.
     */
    @Test
    fun `muafiyet listesinde gereksiz satir yok`() {
        val redundant = EXEMPT.keys.filter { name ->
            viewModels.firstOrNull { it.nameWithoutExtension == name }
                ?.readText()
                ?.contains(SAVE_HOOK) == true
        }

        assertEquals(
            "Şu ViewModel'ler durumunu koruyor ama muafiyet listesinde: $redundant. " +
                "Satır hem işlevsiz hem yanıltıcı; silinmeli.",
            emptyList<String>(),
            redundant,
        )
    }

    private companion object {
        /**
         * Durumun korunduğunun **tek kanıtı**: `onStateChanged` ezmesi.
         *
         * İlk hâl yalnız `SavedStateHandle` adının geçmesine bakıyordu ve **çok
         * gevşekti**: Hilt gezinme argümanlarını da `SavedStateHandle` ile
         * veriyor, yani bir kimlik parametresi alan her ViewModel "karar
         * verilmiş" sayılıyordu. `SavedRecipeDetailViewModel` tam olarak
         * böyleydi — handle'ı yalnız tarif kimliği için alıyor, hiçbir durumu
         * korumuyor, ama kapıdan geçiyordu (3 Eylül 2026 öz denetimi).
         *
         * ADR-0014 Karar 1 kaydetmenin **tek noktadan** geçtiğini söylüyor:
         * `MviViewModel.onStateChanged`. Kapının araması gereken işaret de o.
         */
        const val SAVE_HOOK = "override fun onStateChanged"

        /**
         * Süreç ölümünde korunacak durumu **olmayan** ViewModel'ler.
         *
         * Her satır bir karardır, bir muafiyet değil: durumun neden korunmaya
         * değmediği yazılı. Yeni bir ekran buraya eklenmeden önce ADR-0014
         * Karar 2 okunmalı — "korunmayacak" da açıkça yazılan bir karardır.
         */
        val EXEMPT = mapOf(
            "AccountViewModel" to
                "Ekranda kullanıcının yazdığı bir alan yok; oturum DataStore'da " +
                    "kalıcı ve akış başlangıçta yeniden okunuyor. Giriş akışının " +
                    "ara durumu (nonce, isSigningIn) **bilerek** korunmaz: " +
                    "nonce'un ömrü iki dakikadır ve süreç ölümünden sonra geri " +
                    "yüklenen bir nonce büyük olasılıkla geçersizdir — korumak, " +
                    "akışı 'geçersiz nonce' hatasıyla başlatmak olurdu (issue #103).",
            "AppStartViewModel" to
                "Açılışta başlangıç hedefini bir kez belirler; kullanıcının " +
                    "düzenlediği bir durumu yok.",
            "CameraViewModel" to
                "Durumun tamamı geçici: izin durumu sistemden yeniden okunur, " +
                    "isCapturing süreçle birlikte ölen işe aittir (ADR-0014 Karar 2).",
            "MainViewModel" to
                "Aktivite kabuğu; tek alanı tema tercihi ve o DataStore'da " +
                    "kalıcı, süreç yeniden doğduğunda akıştan yeniden okunuyor. " +
                    "Kullanıcının bu ViewModel'de düzenlediği bir şey yok " +
                    "(ADR-0014 Karar 2).",
            "HistoryRecipeDetailViewModel" to
                "Tarif kimliğe göre Room'dan okunur; kimlik gezinme argümanıdır " +
                    "ve platform tarafından zaten korunur.",
            "SavedRecipeDetailViewModel" to
                "Tarif kimliğe göre Room'dan okunur; kullanıcı bu ekranda metin " +
                    "girmez.",
            "SettingsViewModel" to
                "Tercihler DataStore'da kalıcı. Tek uçucu alan allergenDraft: " +
                    "tek kelimelik bir giriş ve ekran listeyi zaten gösteriyor, " +
                    "yeniden yazmanın maliyeti Bundle bütçesini harcamaya değmez " +
                    "(ADR-0014 Karar 3).",
            "UpdateRequiredViewModel" to
                "Zorunlu güncelleme durumu Konsey kararı gereği yalnız bellek " +
                    "içidir (DataStore/Bundle'a yazılmaz; taban geri çekilirse " +
                    "kalıcı bayrak istemciyi kilitlemesin diye). Tek alan olan " +
                    "isLaunchingUpdate süreçle birlikte ölen geçici akış " +
                    "durumudur (issue #237, ADR-0014 Karar 2).",
        )
    }
}
