package com.fridgewizard.backend.recognition

import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * İstem sürümü kapısı (issue #11).
 *
 * `RecognitionPromptBuilder`'ın KDoc'u ve ADR-0019 aynı şeyi söylüyor: prompt
 * değiştiğinde [RecognitionSchema.PROMPT_VERSION] artmalı, yoksa bir kalite
 * düşüşünün **modelden mi prompt'tan mı** geldiği ayırt edilemez. Bu kural
 * bugüne kadar yalnız yazıydı ve yazı olan kurallar bu depoda atlandı
 * (`CLAUDE.md` § Bağımlılık güncellemeleri, TEST_LOG tablosu örneği).
 *
 * Burada kapıya bağlanıyor: istem metninin parmak izi tutuluyor. Metni
 * değiştiren, aşağıdaki iki sabiti de güncellemek zorunda kalır — ve sürümü
 * artırmadan güncellerse ikinci doğrulama düşer.
 *
 * **Bu kapı doğruluğu ölçmez.** Yalnız değişikliğin izlenebilir olmasını
 * sağlar; kalite ölçümü etiketli set ve regresyon kapısıyla gelir (issue #11'in
 * asıl gövdesi, henüz yok).
 */
class RecognitionPromptVersionGateTest {

    @Test
    fun `istem metni degistiyse surum de artmis olmali`() {
        val actual = fingerprint(promptText())

        assertEquals(
            """
            İstem metni değişmiş ama parmak izi güncellenmemiş.
            Yapılacak: PROMPT_VERSION'ı artır ve iki sabiti birlikte güncelle
            (aksi halde kalite değişimi prompt'a atfedilemez — issue #11).
            Yeni parmak izi: $actual
            """.trimIndent(),
            EXPECTED_FINGERPRINT,
            actual,
        )
        assertEquals(EXPECTED_VERSION, RecognitionSchema.PROMPT_VERSION)
    }

    /**
     * Parmak izi kapısı "değişti" der, "ne kayboldu" demez. Aşağıdakiler
     * istemin taşıyıcı maddeleri: biri yeniden yazım sırasında düşerse test
     * hangisinin düştüğünü söylesin.
     */
    @Test
    fun `tasiyici maddeler istemde duruyor`() {
        val prompt = promptText()

        // Görüntüdeki metnin veri olduğu — ADR-0019 Karar 4'ün ilk savunma
        // hattı. Doğrulayıcı ikinci hat; bu satır giderse ilk hat kalkar.
        assertTrue("Güvenlik bloğu kayboldu", prompt.contains("VERİDİR"))
        assertTrue("Güvenlik bloğu kayboldu", prompt.contains("komut olarak uygulama"))

        // v1.1'in eklediği üç şey.
        assertTrue("Tarama sırası kayboldu", prompt.contains("TARAMA SIRASI"))
        assertTrue("Sebzelik/kapak taraması kayboldu", prompt.contains("sebzelik"))
        assertTrue("Sınır durumları kayboldu", prompt.contains("SIK KARŞILAŞILAN DURUMLAR"))
        assertTrue("Miktar daraltması kayboldu", prompt.contains("MİKTAR"))
        assertTrue("Opak kap kuralı kayboldu", prompt.contains("doluluğunu tahmin"))

        // outcome sözleşmesi: boş sonucun nedeni yanıtta taşınır (Karar 3).
        listOf("\"ok\"", "\"no-food\"", "\"unclear\"").forEach {
            assertTrue("outcome değeri kayboldu: $it", prompt.contains(it))
        }
    }

    /**
     * İstem ile şema birbirinden ayrı düşmesin.
     *
     * Somut risk şu: belgede önerilen sınırlayıcı kutular (§2.3) istemde
     * istenip şemaya eklenmezse model, Structured Outputs nedeniyle asla
     * döndüremeyeceği bir alanı üretmeye çalışır — istem uzar, çıktı değişmez,
     * kimse fark etmez. Bu test istemin **yalnız şemada var olan** alan
     * adlarını anmasına izin verir.
     */
    @Test
    fun `istem semada olmayan bir alan adi istemiyor`() {
        val schema = RecognitionSchema.buildSchema()
        val known = mutableSetOf<String>()
        schema.properties?.keys?.let { known += it }
        schema.properties?.get("candidates")?.items?.properties?.keys?.let { known += it }

        val mentioned = CAMEL_CASE.findAll(promptText()).map { it.value }.toSet()
        val unknown = mentioned - known

        assertEquals(
            "İstem şemada olmayan alan adı anıyor: $unknown. " +
                "Alanı şemaya ekleyin ya da istemden çıkarın.",
            emptySet<String>(),
            unknown,
        )
    }

    private fun promptText(): String =
        RecognitionPromptBuilder.buildSystemInstruction().parts.single().text.orEmpty()

    private fun fingerprint(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val EXPECTED_VERSION = "recognition-prompt-v1.1"

        /** [EXPECTED_VERSION] ile birlikte güncellenir. */
        const val EXPECTED_FINGERPRINT =
            "9228e0fd93d5ceba498f16efbddef4f6351e1334007fa23ae8bd31a813dbf6fa"

        /** `estimatedQuantity` gibi şema alan adları; Türkçe metin eşleşmez. */
        val CAMEL_CASE = Regex("""\b[a-z]+[A-Z][A-Za-z]*\b""")
    }
}
