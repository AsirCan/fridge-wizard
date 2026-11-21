package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Katman sınırı kapısı (issue #35, ADR-0017).
 *
 * Modül ayrımı bağımlılık yönünü **derleyici** düzeyinde korur: `:core:model`
 * ve `:core:common` `:app`'i göremez, çünkü aralarında bağımlılık kenarı yok.
 * `:app`'in içinde kalan katmanlar (`domain`, `data`, `presentation`, `ui`,
 * `di`) ise hâlâ aynı modülde: aralarındaki yön yalnız paket düzeniyle duruyor
 * ve bir `import` satırı onu sessizce çiğneyebilir. Bu test o boşluğu kapatır;
 * kural, katman kendi modülüne çıktığında derleyiciye devredilir.
 *
 * **Kapının göremediği şey:** tam nitelikli kullanım
 * (`com.fridgewizard.app.data.Foo()` biçiminde, `import` satırı olmadan).
 * Kotlin'de bu neredeyse hiç yazılmaz ve kural motorları (Konsist, ArchUnit
 * kaynak modu) da aynı sınırla çalışır. Kapı "import edilmemiş bir ihlal
 * yoktur" demez, "import edilen her şey yönü koruyor" der.
 */
class LayerDependencyTest {

    private companion object {
        const val APP_PACKAGE = "com.fridgewizard.app"

        /** Paket olmayan kök tipler: `R`, `BuildConfig`, `MainActivity`… */
        const val ROOT = "<kök>"

        /**
         * Ayrı modüllere çıkmış katmanlar (ADR-0017). Bağımlılık yönü artık
         * `settings.gradle.kts` + modül `dependencies` bloklarıyla korunuyor;
         * bu kapı onları tekrar denetlemez, çünkü ihlali zaten derleme hatası.
         */
        val MODULE_LAYERS = setOf("core")

        /**
         * Katman → o katmanın import edebileceği katmanlar.
         *
         * Yön Clean Architecture'ın kendisidir (ADR-0001): dışarıdaki katman
         * içeridekini bilir, tersi olmaz. `di` bilinçli olarak hepsini görür —
         * bileşim kökü tanımı gereği her katmanı tanır.
         */
        val ALLOWED: Map<String, Set<String>> = mapOf(
            "domain" to setOf("domain"),
            "data" to setOf("data", "domain"),
            "presentation" to setOf("presentation", "domain", "ui", ROOT),
            "ui" to setOf("ui"),
            "di" to setOf("di", "data", "domain", "presentation", "ui", ROOT),
            ROOT to setOf("presentation", "ui", "di", ROOT),
        )

        /**
         * `ui` katmanının kök paketten import edebileceği tek sembol: `R` (ve
         * `R.font` gibi iç sınıfları).
         *
         * `ui/theme` marka yazı tipi kaynaklarını (`R.font.plus_jakarta_sans_*`)
         * okur (issue #241). `ALLOWED` haritasında `"ui"` katmanına doğrudan
         * [ROOT] açmak `MainActivity`, `FridgeWizardApplication`, `BuildConfig`
         * gibi tüm kök tipleri de serbest bırakacağından, istisna yalnız
         * `com.fridgewizard.app.R` (ve alt sembolleri) ile sınırlandırılmıştır.
         * Katman `:core:designsystem` modülüne taşındığında kendi `R` sınıfını
         * kullanacak ve bu istisna kaldırılacaktır.
         */
        const val UI_ALLOWED_ROOT_IMPORT = "$APP_PACKAGE.R"

        /**
         * `domain` katmanının tek Android bağımlılığı.
         *
         * `RecipeHistoryRepository`/`SavedRecipeRepository` sayfalanmış okuma
         * için `PagingData` döndürüyor (issue #34). Bu, katmanı bugün saf
         * Kotlin modülüne taşınamaz kılan **tek** bağdır ve sessizce atlanmıyor:
         * kaldırılması ya da soyutlanması `:domain` modülünün ön koşulu olarak
         * ADR-0017'de kayıtlı. Listeye ikinci bir satır eklenmesi, o kararın
         * yeniden verilmesi demektir.
         */
        val DOMAIN_ANDROID_EXCEPTIONS = setOf("androidx.paging.PagingData")
    }

    private val sourceRoot = File("src/main/java/com/fridgewizard/app")

    private val sourceFiles: List<File> by lazy {
        assertTrue(
            "Kaynak kökü bulunamadı: ${sourceRoot.absolutePath}",
            sourceRoot.isDirectory,
        )
        sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    @Test
    fun `her ust duzey paket bir katman olarak tanimli`() {
        val packages = sourceRoot.listFiles().orEmpty()
            .filter { it.isDirectory }
            .map { it.name }
            .toSet()

        val unknown = packages - ALLOWED.keys - MODULE_LAYERS
        assertTrue(
            "Katman haritasında tanımsız paket(ler) var: $unknown. Yeni bir üst düzey " +
                "paket, kuralsız bir katman demektir: kapı onu denetlemez ve bağımlılık " +
                "yönü sessizce serbest kalır. ALLOWED haritasına yönüyle birlikte ekleyin " +
                "(ADR-0017).",
            unknown.isEmpty(),
        )
    }

    @Test
    fun `katman bagimlilik yonu korunuyor`() {
        val violations = sourceFiles.flatMap { file ->
            val from = layerOf(file)
            // Haritada olmayan katman "hiçbir şeyi göremez" sayılır: kayıtsız
            // bir paketin ihlali burada okunur bir liste olarak çıkar, harita
            // aramasından gelen ham bir istisna olarak değil.
            val allowed = ALLOWED[from].orEmpty()
            file.readLines()
                .filterNot { isUiAllowedRootImport(from, it) }
                .mapNotNull(::importedLayer)
                // Ayrı modüle çıkmış katmanlar her yerden görülebilir: yönü
                // modül grafiği koruyor, bu harita değil.
                .filterNot { it in MODULE_LAYERS }
                .filter { it !in allowed }
                .distinct()
                .map { "${file.relativeTo(sourceRoot).path}: $from -> $it" }
        }

        assertTrue(
            "Katman ihlali:\n${violations.joinToString("\n")}\n\n" +
                "İzin verilen yön ADR-0001/ADR-0017'de: domain hiçbir katmanı, " +
                "presentation veri katmanını bilmez. Gerçekten gerekliyse önce kararı " +
                "değiştirin (ADR), sonra bu haritayı.",
            violations.isEmpty(),
        )
    }

    @Test
    fun `domain katmani Android'e baglanmiyor`() {
        val androidImports = sourceFiles
            .filter { layerOf(it) == "domain" }
            .flatMap { file ->
                file.readLines()
                    .mapNotNull { line -> line.removePrefixOrNull("import ") }
                    .filter { it.startsWith("android.") || it.startsWith("androidx.") }
                    .filterNot { it in DOMAIN_ANDROID_EXCEPTIONS }
                    .map { "${file.relativeTo(sourceRoot).path}: $it" }
            }

        assertTrue(
            "domain katmanında belgelenmemiş Android bağımlılığı:\n" +
                "${androidImports.joinToString("\n")}\n\n" +
                "Bu katman `:domain` modülüne çıkacak (ADR-0017 § sonraki adaylar); her yeni " +
                "Android bağı o taşımayı bir adım daha pahalı hâle getirir. Zorunluysa " +
                "DOMAIN_ANDROID_EXCEPTIONS'a gerekçesiyle eklenmeli.",
            androidImports.isEmpty(),
        )
    }

    /**
     * Kapının kendisini sınar.
     *
     * Bir kural testinin sessiz ölüm biçimi, ayrıştırıcısının hiçbir şey
     * görmemesidir: `importedLayer` bir gün null döndürmeye başlarsa yukarıdaki
     * testler **yeşil** kalır ve kural yıllarca çalışmıyor sanılır.
     */
    @Test
    fun `kapi gercekten bir ihlali yakaliyor`() {
        assertEquals("data", importedLayer("import $APP_PACKAGE.data.repository.RoomPantryRepository"))
        assertEquals("presentation", importedLayer("import $APP_PACKAGE.presentation.mvi.MviViewModel"))
        assertEquals(ROOT, importedLayer("import $APP_PACKAGE.R"))
        assertEquals("core", importedLayer("import $APP_PACKAGE.core.model.Recipe"))

        // Uygulama dışı importlar kurala girmez.
        assertEquals(null, importedLayer("import kotlinx.coroutines.flow.Flow"))
        assertEquals(null, importedLayer("import com.fridgewizard.shared.measurement.MeasurementUnit"))
        assertEquals(null, importedLayer("// import $APP_PACKAGE.data.Sahte"))

        // Ayrıştırıcı çalışıyorsa, yasak bir kenar gerçekten ihlal sayılır.
        assertTrue(
            "presentation -> data ihlal sayılmalı",
            importedLayer("import $APP_PACKAGE.data.X") !in ALLOWED.getValue("presentation"),
        )
        assertTrue(
            "ui -> ROOT (MainActivity) ihlal sayılmalı",
            !isUiAllowedRootImport("ui", "import $APP_PACKAGE.MainActivity") &&
                importedLayer("import $APP_PACKAGE.MainActivity") !in ALLOWED.getValue("ui"),
        )
        assertTrue(
            "ui -> R ve R.font dar istisna kapsamında olmalı",
            isUiAllowedRootImport("ui", "import $APP_PACKAGE.R") &&
                isUiAllowedRootImport("ui", "import $APP_PACKAGE.R.font"),
        )
        assertTrue(
            "R istisnası yalnız ui katmanına tanınmalı",
            !isUiAllowedRootImport("domain", "import $APP_PACKAGE.R"),
        )

        // Katman çıkarımı dosya yolundan doğru okunuyor mu.
        assertEquals("presentation", layerOf(sourceRoot.resolve("presentation/mvi/MviViewModel.kt")))
        assertEquals(ROOT, layerOf(sourceRoot.resolve("MainActivity.kt")))
    }

    /**
     * `ui` katmanının yalnız [UI_ALLOWED_ROOT_IMPORT] (`com.fridgewizard.app.R`
     * ve `R.font` gibi iç sınıfları) importuna tanınan dar istisna (issue #241).
     */
    private fun isUiAllowedRootImport(from: String, line: String): Boolean {
        if (from != "ui") return false
        val imported = line.trim().removePrefixOrNull("import ")?.substringBefore(" as ")?.trim()
            ?: return false
        return imported == UI_ALLOWED_ROOT_IMPORT || imported.startsWith("$UI_ALLOWED_ROOT_IMPORT.")
    }

    /** Dosyanın katmanı: kaynak kökünden sonraki ilk dizin; kökteki dosyalar [ROOT]. */
    private fun layerOf(file: File): String =
        file.relativeTo(sourceRoot).path.replace('\\', '/').substringBefore('/', ROOT)

    /**
     * Import satırının hedef katmanı; uygulama paketi dışındaki importlar için
     * `null`. Modül katmanları ([MODULE_LAYERS]) her yerden görülebildiği için
     * adlarıyla döner ve kural haritasında aranmaz.
     */
    private fun importedLayer(line: String): String? {
        val imported = line.trim().removePrefixOrNull("import ")?.substringBefore(" as ") ?: return null
        val relative = imported.removePrefixOrNull("$APP_PACKAGE.") ?: return null
        val head = relative.substringBefore('.')
        return when {
            head in MODULE_LAYERS -> head
            // `R`, `BuildConfig`, `MainActivity`: paket değil, kökteki tip.
            head.firstOrNull()?.isUpperCase() == true -> ROOT
            else -> head
        }
    }

    private fun String.removePrefixOrNull(prefix: String): String? =
        if (startsWith(prefix)) removePrefix(prefix) else null
}
