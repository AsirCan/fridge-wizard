package com.fridgewizard.app.architecture

import com.fridgewizard.app.data.image.AndroidImageEncoder
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gizlilik politikasının **kodla uyumlu kaldığını** denetler (issue #9).
 *
 * Politika bir pazarlama metni değil, davranış taahhüdüdür: *"görsel yalnız
 * işlem süresince bellekte"*, *"geçmişte en fazla 20 kayıt"*, *"reklam yok,
 * analitik yok"* gibi cümleler ölçülebilir iddialardır. Kod değişip metin
 * değişmezse politika sessizce yalan söylemeye başlar — ve bu, Play'in Veri
 * Güvenliği beyanıyla da çelişir.
 *
 * Issue #9'un *"backend loglama/analitik eklendikçe politikanın güncel tutulma
 * süreci"* maddesinin teknik karşılığı budur: süreç bir hatırlatma değil, bir
 * kapıdır.
 *
 * Denetlenen yalnız makine-doğrulanabilir iddialar. "Fotoğraf saklanmıyor" gibi
 * cümleler kod okumasıyla doğrulanır ve buraya sığmaz; onlar politika
 * güncellenirken elle gözden geçirilir.
 */
class PrivacyPolicyClaimsTest {

    private val repoRoot = File("..")

    private val policies: List<Pair<String, String>> by lazy {
        listOf("docs/gizlilik-politikasi.md", "docs/privacy-policy.md").map { path ->
            val file = repoRoot.resolve(path)
            assertTrue("gizlilik politikası bulunamadı: ${file.absolutePath}", file.isFile)
            path to file.readText()
        }
    }

    @Test
    fun `iki dilde de politika var ve bos degil`() {
        policies.forEach { (path, text) ->
            assertTrue("$path çok kısa; metin eksik olabilir", text.length > 2_000)
        }
    }

    /**
     * Politikadaki sayılar koddaki sabitlerle aynı olmalı. Sabit değişip metin
     * değişmezse kullanıcıya yanlış bir taahhüt verilmiş olur.
     */
    @Test
    fun `politikadaki sayilar koddaki sabitlerle ayni`() {
        val claims = mapOf(
            "geçmiş kayıt sınırı" to RecipeHistoryRepository.MAX_ENTRIES.toString(),
            "görsel en uzun kenar" to AndroidImageEncoder.MAX_DIMENSION_PX.toString(),
            // Bu sabit private bir companion'da; görünürlüğünü yalnız test
            // görsün diye gevşetmek, üretim API'sini teste göre şekillendirmek
            // olurdu. Kaynaktan okumak aynı bağı kuruyor.
            "oturum içi tanıma önbelleği" to constantFromSource(
                "app/src/main/java/com/fridgewizard/app/data/repository/" +
                    "RemoteIngredientRecognitionRepository.kt",
                "DEFAULT_MAX_CACHED_IMAGES",
            ),
        )

        policies.forEach { (path, text) ->
            claims.forEach { (label, value) ->
                assertTrue(
                    "$path içinde '$label' için $value geçmiyor. Kod sabiti değiştiyse " +
                        "politika metni de güncellenmeli (issue #9).",
                    text.contains(value),
                )
            }
        }
    }

    /**
     * Politika "reklam yok, analitik yok, çökme izleme yok" diyor. Bir gün
     * eklenirse (issue #12) bu test kırmızıya döner ve politikanın önce
     * güncellenmesi gerektiğini hatırlatır.
     *
     * ADR-0020'nin bütün gerekçesi bu cümlenin doğru kalmasına dayanıyor:
     * çökme izleme SDK'sız yapılıyor, çünkü SDK yokken *"kişisel veri rapora
     * girmez"* kuralı bir disiplin değil **yapısal** bir gerçek.
     *
     * Kapının ilk hâli yalnız `app/build.gradle.kts`'ye bakıyordu ve bir
     * kütüphane sürüm kataloğuna ya da başka bir modülün derleme dosyasına
     * eklendiğinde sessiz kalırdı. Kendi kör noktası olan bir kapı, kararı bir
     * sonraki bağımlılık eklemesinde sessizce geçersizleştirir; tarama tüm
     * Gradle derleme dosyalarını ve sürüm kataloğunu kapsar (ADR-0020 Karar 4).
     */
    @Test
    fun `analitik reklam veya cokme izleme bagimliligi yok`() {
        val scanned = dependencyDeclarationFiles()
        assertTrue(
            "Taranacak derleme dosyası bulunamadı; kapı hiçbir şey ölçmüyor demektir.",
            scanned.size >= 4,
        )

        val found = scanned.flatMap { file ->
            val text = file.readText().lowercase()
            TRACKING_LIBRARIES.filter { text.contains(it) }.map { file.path to it }
        }

        assertTrue(
            "Politika 'reklam yok, analitik yok, çökme izleme yok' diyor ama şu " +
                "bağımlılıklar bulundu: $found.\nÖnce gizlilik politikası, ADR-0020 ve " +
                "Play Veri Güvenliği formu güncellenmeli (issue #9, #12, #8), sonra bu " +
                "liste.\nTaranan dosyalar: ${scanned.map { it.path }}",
            found.isEmpty(),
        )
    }

    /**
     * Bağımlılık beyan eden her dosya: sürüm kataloğu ve tüm `*.gradle.kts`.
     *
     * `build/` ve `.gradle/` dışarıda — orada üretilmiş kopyalar bulunur ve
     * kapı kendi çıktısını tarayarak gürültü üretirdi.
     */
    private fun dependencyDeclarationFiles(): List<File> =
        repoRoot.walkTopDown()
            .onEnter { it.name !in GENERATED_DIRECTORIES }
            .filter { it.isFile }
            .filter { it.name == "libs.versions.toml" || it.name.endsWith(".gradle.kts") }
            .sortedBy { it.path }
            .toList()

    /**
     * Beyan edilen izin listesi **sabitlenmiştir**: politikanın "İzinler"
     * bölümü bu üçünü tek tek sayıyor ve her biri için "verilmezse ne olur"
     * yazıyor. Manifest'e bir izin eklenirse üç belge de değişmeli (issue #9).
     *
     * Liste #164'te bir kez genişledi (CAMERA → + POST_NOTIFICATIONS +
     * SCHEDULE_EXACT_ALARM) ve genişlemesi **tam olarak buradan** görüldü:
     * kapı, manifest değiştiği anda kırmızıya döndü ve belgeler onunla
     * birlikte güncellendi. İşleyişin kanıtı bu.
     */
    @Test
    fun `uygulamanin beyan ettigi izinler sabit listede`() {
        val manifest = repoRoot.resolve("app/src/main/AndroidManifest.xml")
        assertTrue("manifest bulunamadı", manifest.isFile)

        val declared = PERMISSION.findAll(manifest.readText())
            .map { it.groupValues[1] }
            .sorted()

        assertEquals(
            "Uygulamanın beyan ettiği izinler değişmiş. Gizlilik politikasının " +
                "(TR+EN) \"İzinler\" bölümü ve docs/data-safety.md yeni izni " +
                "gerekçesiyle yazmalı, sonra bu liste güncellenmeli (issue #9, #164).",
            DECLARED_PERMISSIONS.sorted(),
            declared.toList(),
        )
    }

    /**
     * `USE_EXACT_ALARM` **beyan edilmemeli**.
     *
     * Kurulumda otomatik verildiği için `SCHEDULE_EXACT_ALARM`'ın kullanıcıyı
     * Ayarlar'a göndermesinden kaçınmanın kolay yolu gibi görünüyor — ve tam
     * bu yüzden bir kapı gerekiyor. Play politikası onu çekirdek işlevi
     * alarm/takvim olan uygulamalara kısıtlıyor; bir tarif uygulamasının
     * pişirme sayacı o tanıma girmiyor (issue #164). Beyan edilmesi mağaza
     * incelemesinde reddedilme riski taşır ve bu, kod incelemesinde kolayca
     * gözden kaçacak tek satırlık bir değişikliktir.
     */
    @Test
    fun `Play tarafinda kisitli exact alarm izni beyan edilmiyor`() {
        val manifest = repoRoot.resolve("app/src/main/AndroidManifest.xml").readText()

        assertFalse(
            "Manifest USE_EXACT_ALARM beyan ediyor. Bu izin Play politikasında " +
                "çekirdek işlevi alarm/takvim olan uygulamalara kısıtlı; pişirme " +
                "sayacı için SCHEDULE_EXACT_ALARM kullanılır (issue #164).",
            manifest.contains("android.permission.USE_EXACT_ALARM"),
        )
    }

    /**
     * "Hesapsız uygulama" iddiaları kodla tutarlı olmalı (issue #103, ADR-0021).
     *
     * Bu kapı, tam olarak deponun daha önce ödediği bedelden doğdu: mağaza
     * metinlerindeki ve gizlilik belgelerindeki hesapsızlık iddiaları hiçbir
     * teste bağlı değildi. Kodda Credential Manager varken belgeler "hesap
     * kavramı yok" demeye devam etseydi kimse fark etmezdi — yazıydı, kapı
     * değildi.
     *
     * Kural tek yönlü: giriş **eklendiği için** iddialar düzeltilmeli. Giriş
     * ileride kaldırılırsa bu test kendiliğinden gevşer.
     */
    @Test
    fun `giris eklendiyse hesapsizlik iddialari kaldirilmis olmali`() {
        val hasSignIn = repoRoot
            .resolve("app/src/main/java/com/fridgewizard/app/presentation/account")
            .let { it.isDirectory && it.walkTopDown().any { file -> file.name.endsWith(".kt") } }

        if (!hasSignIn) return

        val storeListing = repoRoot.resolve("docs/store-listing.md")
        assertTrue("mağaza metni bulunamadı", storeListing.isFile)
        val storeText = storeListing.readText()

        FORBIDDEN_ACCOUNTLESS_CLAIMS.forEach { claim ->
            assertFalse(
                "docs/store-listing.md hâlâ \"$claim\" diyor ama uygulamada Google ile " +
                    "giriş var (issue #103). Mağaza metni yanlış bir taahhüt veriyor.",
                storeText.contains(claim, ignoreCase = true),
            )
        }

        // Gizlilik belgeleri ve Data Safety, girişten **söz etmek zorunda**:
        // cihazda duran e-posta yeni bir kişisel veridir.
        listOf(
            "docs/gizlilik-politikasi.md",
            "docs/privacy-policy.md",
            "docs/data-safety.md",
        ).forEach { path ->
            val file = repoRoot.resolve(path)
            assertTrue("belge bulunamadı: $path", file.isFile)
            assertTrue(
                "$path Google ile girişten söz etmiyor; uygulamada giriş var (issue #103).",
                file.readText().contains("Google", ignoreCase = true),
            )
        }
    }

    /** Kaynaktaki `const val <ad> = <sayı>` değerini okur. */
    private fun constantFromSource(path: String, name: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("kaynak bulunamadı: ${file.absolutePath}", file.isFile)
        val match = Regex("""const val $name = (\d+)""").find(file.readText())
        assertTrue("$name sabiti $path içinde bulunamadı", match != null)
        return match!!.groupValues[1]
    }

    private companion object {

        /**
         * Manifestte beyan edilmesi **beklenen** izinler. Liste bilinçli
         * olarak tam: eksiği kadar fazlası da kapıyı kırmızıya döndürür,
         * çünkü sessizce eklenen bir izin gizlilik belgelerini yalancı yapar.
         */
        val DECLARED_PERMISSIONS = listOf(
            "android.permission.CAMERA",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.SCHEDULE_EXACT_ALARM",
        )

        /**
         * Google ile giriş varken mağaza metninde bulunamayacak ifadeler.
         *
         * Liste bilinçli olarak **dar ve tam ifade** üzerine kurulu. İlk hâli
         * "no account" alt dizesini yasaklıyordu ve *"No account required.
         * Everything works signed out."* cümlesini de yakalıyordu — oysa o
         * cümle hem doğru hem tam olarak söylemek istediğimiz şey. Kaba bir
         * kapı, doğru metni yazmayı cezalandırır ve kaçınılmaz olarak
         * devre dışı bırakılır.
         */
        val FORBIDDEN_ACCOUNTLESS_CLAIMS = listOf(
            "hesapsız",
            "no ads, no account",
            "No account needed",
            "Hesap açmanız gerekmez",
            "hesap kavramı yok",
        )

        val PERMISSION = Regex("""<uses-permission android:name="([^"]+)"""")

        /** Üretilmiş kopyaların bulunduğu, taramanın girmemesi gereken dizinler. */
        val GENERATED_DIRECTORIES = setOf("build", ".gradle", ".git", ".idea", ".kotlin")

        /** Adı geçtiğinde politikanın yalanlanacağı kütüphaneler. */
        val TRACKING_LIBRARIES = listOf(
            "crashlytics",
            "firebase-analytics",
            "sentry",
            "bugsnag",
            "play-services-ads",
            "appsflyer",
            "amplitude",
            "mixpanel",
        )
    }
}
