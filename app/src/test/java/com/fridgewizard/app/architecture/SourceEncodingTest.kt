package com.fridgewizard.app.architecture

import java.io.File
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kaynak dosyalarda **çift kodlanmış** (mojibake) metin olmadığını denetler.
 *
 * ## Kapının doğduğu kusur
 *
 * Ölçüldü (8 Eyl 2026): iki dosyanın açıklamalarında dokuz satır bozuktu.
 * `AppErrorMessages.kt`'nin ilk satırı `kullanıcıya gösterilecek` yerine
 * her Türkçe harfi iki kat kodlanmış hâlde taşıyordu — örneğin `ı` harfi
 * `C4 B1` yerine `C3 84 C2 B1` olarak duruyordu.
 *
 * Bozulma şu yoldan doğuyor: dosya bir kez UTF-8 yazılıyor, sonra bir araç
 * onu **cp1252** sanıp yeniden UTF-8'e yazıyor.
 *
 * Kusur derlemeyi bozmuyor ve hiçbir test kırmıyor — yalnız **okunamıyor**.
 * Bu depoda bunun bedeli sıradan bir projedekinden büyük: açıklamalar
 * kararların **tek** yazılı kaynağı ve okunamayan bir gerekçe, olmayan bir
 * gerekçeyle aynı kapıya çıkıyor.
 *
 * ## Nasıl denetleniyor
 *
 * Desen aramak yerine **dönüşümün kendisi** deneniyor: bir metni cp1252'ye
 * geri yazmak **ve** sonucu UTF-8 olarak çözmek başarılı olur ve farklı bir
 * metin verirse, o metin çift kodlanmıştır.
 *
 * Bu, desen listesinden güvenilir. Türkçe'de meşru olarak geçen `Â` (*ZEKÂ*)
 * ve `â` (*kâğıt*) bir desen listesini yanlış yere kırmızıya döndürürdü;
 * dönüşüm denemesi onları **kendiliğinden** eliyor:
 *
 * | Girdi | cp1252'ye yazılabilir mi | UTF-8 olarak çözülür mü | Sonuç |
 * |---|---|---|---|
 * | çift kodlanmış `ı` | ✅ `C4 B1` | ✅ → `ı` | **bozuk** |
 * | doğru `ı` | ❌ cp1252'de yok | — | temiz |
 * | doğru `ö` | ✅ `F6` | ❌ tek başına geçersiz UTF-8 | temiz |
 * | `Â` | ✅ `C2` | ❌ tek başına geçersiz UTF-8 | temiz |
 *
 * ## Bu dosya neden kendi kapısından geçiyor
 *
 * Örnekler kaynakta **düz metin olarak yazılmıyor**; [mojibake] ile üretiliyor.
 * Bozuk diziyi buraya elle yazmak, kapıyı kendi dosyasında kırmızıya döndürür
 * ve tek çare bir muafiyet listesi olurdu — kapının ilk deliği.
 */
class SourceEncodingTest {

    private val repoRoot = File("..")

    /**
     * Taranan dosyalar: kaynak dizinleri, `.github` (workflow açıklamaları da
     * Türkçe) ve **kök dizindeki** belgeler — `CLAUDE.md`, `CONTRIBUTING.md`,
     * `TEST_LOG.md` deponun en yoğun Türkçe metinleri ve hiçbiri bir kaynak
     * dizininde değil.
     *
     * `build/` ve `bin/` **dışarıda**: ikisi de üretilmiş kopya ve kaynağı
     * düzeltmek onları da düzeltir.
     */
    private val scanned: List<File> by lazy {
        val fromDirectories = listOf("app/src", "core", "shared/src", "backend/src", "docs", ".github")
            .map { repoRoot.resolve(it) }
            .filter { it.isDirectory }
            .flatMap { root ->
                root.walkTopDown()
                    .filter { it.isFile && it.extension in SOURCE_EXTENSIONS }
                    .filterNot { file -> file.invariantPath().contains("/build/") }
                    .filterNot { file -> file.invariantPath().contains("/bin/") }
                    .toList()
            }
        val fromRoot = repoRoot.listFiles().orEmpty()
            .filter { it.isFile && it.extension in SOURCE_EXTENSIONS }

        fromDirectories + fromRoot
    }

    @Test
    fun `tarayici bozulmadi`() {
        // Ayrıştırıcı bozulursa aşağıdaki test boş listeyle yeşil kalırdı.
        assertTrue("Hiç kaynak dosya taranmadı: ${scanned.size}", scanned.size >= 200)
        // Üç ayrı kaynak: modül kaynağı, kök belge, workflow. Biri kopsa
        // kapının kapsamı sessizce daralırdı.
        listOf("AppErrorMessages.kt", "CLAUDE.md", "backend-deploy.yml").forEach { name ->
            assertTrue(
                "Beklenen dosya taramada yok: $name",
                scanned.any { it.name == name },
            )
        }
    }

    /** Kapının **ısırdığı** gösterilmeli; hiç kırmızıya dönmeyen kural sessizdir. */
    @Test
    fun `cift kodlanmis metin taninir`() {
        listOf("kullanıcı", "gösterilecek", "doğrulandı", "yerelleştirilmiş").forEach { original ->
            val broken = mojibake(original)

            assertNotEquals("üretim bozmadıysa test bir şey ölçmüyor", original, broken)
            assertEquals("girdi: $original", original, demojibake(broken))
        }
    }

    /** Meşru Türkçe yanlış yere bozuk sayılmamalı. */
    @Test
    fun `dogru kodlanmis Turkce bozuk sayilmaz`() {
        listOf("kullanıcı", "gösterilecek", "ZEKÂ", "kâğıt", "yerelleştirilmiş", "çorba", "№1")
            .forEach { assertNull("girdi: $it", demojibake(it)) }
    }

    @Test
    fun `kaynak dosyalarda cift kodlanmis metin yok`() {
        val broken = scanned.mapNotNull { file ->
            val lines = file.readText()
                .lineSequence()
                .withIndex()
                .filter { (_, line) -> demojibake(line) != null }
                .map { (index, _) -> index + 1 }
                .toList()
            if (lines.isEmpty()) null else "${file.invariantPath()}:${lines.joinToString(",")}"
        }

        assertEquals(
            "Şu dosyalarda çift kodlanmış (mojibake) metin var: $broken.\n" +
                "Dosya bir kez UTF-8 yazılıp sonra cp1252 sanılarak yeniden yazılmış. " +
                "Derlemeyi bozmaz ama açıklamalar okunamaz hâle gelir — ve bu depoda " +
                "açıklamalar kararların tek yazılı kaynağı.",
            emptyList<String>(),
            broken,
        )
    }

    /**
     * Metin çift kodlanmışsa **düzeltilmiş hâlini**, değilse `null` döndürür.
     *
     * Yalnız ASCII olmayan koşular denenir: dosyanın tamamını tek seferde
     * çevirmek, içinde cp1252'de karşılığı olmayan tek bir harf (`ı`) olduğu
     * anda başarısız olur ve gerçek bozukluğu gizlerdi.
     */
    private fun demojibake(text: String): String? {
        val repaired = NON_ASCII_RUN.replace(text) { match ->
            roundTrip(match.value) ?: match.value
        }
        return repaired.takeIf { it != text }
    }

    /**
     * Kusurun **üretim** yönü: doğru UTF-8 metni cp1252 sanarak okumak.
     *
     * Testin girdisi böyle üretiliyor ki bozuk dizi kaynağa düz metin olarak
     * yazılmasın (bkz. sınıf açıklaması).
     */
    private fun mojibake(text: String): String =
        String(text.toByteArray(StandardCharsets.UTF_8), CP1252)

    /**
     * Koşuyu cp1252'ye yazıp UTF-8 olarak çözmeyi dener.
     *
     * İki yönde de **REPORT**: sessiz `?` ikamesi, çevrilemeyen bir harfi
     * başarı gibi gösterir ve kapı meşru metni bozuk sayardı.
     */
    private fun roundTrip(run: String): String? {
        val encoder = CP1252.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val bytes = runCatching { encoder.encode(CharBuffer.wrap(run)) }.getOrNull() ?: return null

        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching { decoder.decode(bytes).toString() }.getOrNull()
    }

    /** Windows ve CI arasında yol karşılaştırmasını sabitler. */
    private fun File.invariantPath(): String = path.replace('\\', '/')

    private companion object {
        val SOURCE_EXTENSIONS = setOf("kt", "kts", "xml", "md", "pro", "yml")
        val CP1252: Charset = Charset.forName("windows-1252")

        /** ASCII olmayan en uzun koşu; mojibake her zaman böyle bir koşu içinde. */
        val NON_ASCII_RUN = Regex("[^\\x00-\\x7F]+")
    }
}
