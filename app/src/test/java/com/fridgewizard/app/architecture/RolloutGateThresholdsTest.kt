package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rollout kapılarının **iki kademeli** kaldığını denetler (issue #238).
 *
 * Kapalı test ile production aynı eşik kümesini paylaştığı sürece iki hata
 * birlikte doğuyordu: Play'in zorunlu kapalı test penceresi (12 testçi × 14
 * gün) 1.000 oturuma ulaşamadığı için kapı hiç açılmıyor, `recognize` ucu ise
 * hiç izlenmiyordu. Bu test belgelerin o kararı hâlâ taşıdığını doğrular;
 * eşiğin **doğru olduğunu** değil, yazılı kaldığını garanti eder.
 *
 * Ölçüm dayanağı (20 Kasım 2026 konsey kararı, p95 27,5 sn) ayrıca aranır:
 * gerekçesiz bir eşik, ilk zor günde sessizce değiştirilen bir eşiktir.
 */
class RolloutGateThresholdsTest {

    private val repoRoot = File("..")

    private val rollout: String by lazy { read("docs/rollout-izleme.md") }
    private val monitoring: String by lazy { read("docs/backend-monitoring.md") }
    private val channels: String by lazy { read("docs/yayin-kanallari.md") }

    @Test
    fun `kapali test ve production icin iki ayri kapi tablosu var`() {
        assertTrue(
            "docs/rollout-izleme.md '$CLOSED_GATE_HEADING' başlığını içermiyor; " +
                "kapalı test kapısı production tablosuna geri karışmış olabilir.",
            rollout.contains(CLOSED_GATE_HEADING),
        )
        assertTrue(
            "docs/rollout-izleme.md '$PRODUCTION_GATE_HEADING' başlığını içermiyor.",
            rollout.contains(PRODUCTION_GATE_HEADING),
        )

        val closed = section(rollout, CLOSED_GATE_HEADING)
        assertGateRow(closed, 1, "12", "14")
        assertGateRow(closed, 2, "3 kez")
        assertGateRow(closed, 3, "triyaj")
        assertGateRow(closed, 4, "%1")
        assertGateRow(closed, 5, "%20")
        assertGateRow(closed, 6, "Kayıtlı")

        // Hacim eşiği kapalı test kapısında olmamalı: 12 × 14 günlük pencere
        // 1.000 oturuma tanım gereği ulaşamaz.
        assertTrue(
            "Kapalı test kapısı hâlâ 1.000 oturum arıyor; Play'in zorunlu " +
                "penceresi bu eşiğe ulaşamaz ve kapı hiç açılmaz.",
            !closed.contains("1.000"),
        )

        val production = section(rollout, PRODUCTION_GATE_HEADING)
        val sessionRow = production.lines().firstOrNull { it.startsWith("| 3 |") }
        assertTrue(
            "Production tablosunda 3. satır (oturum sayısı) bulunamadı; " +
                "satır numarası değiştiyse bu kapıdaki çapa da güncellenmeli.",
            sessionRow != null,
        )
        assertTrue(
            "3. satır '%20' ile sınırlanmıyor: $sessionRow",
            sessionRow!!.contains("%20"),
        )
        assertTrue(
            "Production tablosu 'veri yetersiz' kararını hâlâ anmıyor.",
            production.contains("veri yetersiz"),
        )
    }

    @Test
    fun `recognize icin p95 metrigi esigi ve uyari politikasi tanimli`() {
        assertTrue(
            "docs/backend-monitoring.md 'bff_recognize_duration_ms' metriğini " +
                "tanımlamıyor; en pahalı uç yine görünmez kalır.",
            monitoring.contains("bff_recognize_duration_ms"),
        )
        assertTrue(
            "Tanıma ucunun yolu metrik filtresinde geçmiyor.",
            monitoring.contains("/api/v1/ingredients/recognize"),
        )

        val thresholdSection = section(monitoring, "### Uç bazlı p95 eşikleri")
        assertTrue(
            "Tanıma ucu eşik tablosunda yok; eşik belgenin başka bir yerinde " +
                "anılıyor olabilir ama kapı tablosunda değil.",
            thresholdSection.contains("/api/v1/ingredients/recognize"),
        )
        assertTrue(
            "Tanıma ucu için p95 eşiği (20 sn) yazılı değil.",
            thresholdSection.contains("20 sn"),
        )
        assertTrue(
            "Tanıma uyarı politikası yok; eşik yalnız tabloda duruyor.",
            thresholdSection.contains("uyarı politikası", ignoreCase = true),
        )
        assertTrue(
            "p95 okuma yöntemi (ALIGN_PERCENTILE_95) tanıma bölümünde yok.",
            monitoring.contains("ALIGN_PERCENTILE_95"),
        )
    }

    @Test
    fun `generate esigi v1_0 icin 15 saniye ve 8 saniye hedef olarak kaldi`() {
        val gateRow = rollout.lines().firstOrNull { it.startsWith("| 7 |") }
        assertTrue(
            "docs/rollout-izleme.md production tablosunda 7. satır (generate " +
                "p95) bulunamadı.",
            gateRow != null,
        )
        assertTrue("generate kapısı 15 sn değil: $gateRow", gateRow!!.contains("< 15 sn"))
        assertTrue("8 sn hedef olarak kalmamış: $gateRow", gateRow.contains("< 8 sn"))

        assertTrue(
            "docs/backend-monitoring.md uyarı tablosu 15 sn kapısını taşımıyor.",
            monitoring.contains("< 15 sn"),
        )
        assertTrue(
            "docs/backend-monitoring.md 8 sn alarm/hedefini kaybetmiş.",
            monitoring.contains("< 8 sn"),
        )
    }

    @Test
    fun `yayin kanallari yeni kapali test kapisina baglaniyor`() {
        assertTrue(
            "docs/yayin-kanallari.md yeni kapıya adıyla bağlanmıyor.",
            channels.containsWrapped(CLOSED_GATE_HEADING.removePrefix("### ")),
        )
        assertTrue(
            "docs/yayin-kanallari.md rollout-izleme.md'ye bağlantı vermiyor.",
            channels.contains("rollout-izleme.md"),
        )

        val templateRow = channels.lines().firstOrNull { it.startsWith("| 3 | Oturum sayısı") }
        assertTrue(
            "Karar şablonunda oturum sayısı satırı bulunamadı.",
            templateRow != null,
        )
        assertTrue(
            "Karar şablonu 1.000 oturumu hâlâ her adımda arıyor: $templateRow",
            templateRow!!.contains("yalnız %20+"),
        )
    }

    @Test
    fun `esik dayanagi tarih ve olcumle yazili`() {
        assertTrue(
            "docs/rollout-izleme.md eşiklerin dayanağını tarihle yazmıyor.",
            rollout.contains("20 Kasım 2026"),
        )
        assertTrue(
            "Son p95 ölçümü (27,5 sn) belgede yok; eşiğin gerekçesi ölçümsüz kalır.",
            rollout.contains("27,5 sn"),
        )
        assertTrue(
            "Düşünme bütçesi varsayımı (LLM_THINKING_BUDGET=0) yazılı değil.",
            rollout.contains("LLM_THINKING_BUDGET=0"),
        )
    }

    /** Başlıktan sonraki bölümü, bir sonraki aynı ya da üst düzey başlığa kadar keser. */
    private fun section(text: String, heading: String): String {
        assertTrue("başlık bulunamadı: $heading", text.contains(heading))
        val rest = text.substringAfter(heading)
        val cut = listOf("\n## ", "\n### ")
            .map { rest.indexOf(it) }
            .filter { it >= 0 }
            .minOrNull() ?: rest.length
        return rest.substring(0, cut)
    }

    /**
     * Belge metni satırlara sarıldığı için cümle parçaları satır sonu
     * içerebilir; karşılaştırma boşluklar tekilleştirilerek yapılır.
     */
    private fun String.containsWrapped(phrase: String): Boolean {
        val normalize = { value: String -> value.replace(Regex("\\s+"), " ").trim() }
        return normalize(this).contains(normalize(phrase))
    }

    /** `| <number> |` ile başlayan satırı bulur ve beklenen parçaları arar. */
    private fun assertGateRow(section: String, number: Int, vararg expected: String) {
        val row = section.lines().firstOrNull { it.startsWith("| $number |") }
        assertTrue("$number. kapı satırı bulunamadı.", row != null)
        expected.forEach { fragment ->
            assertTrue("$number. kapı satırında '$fragment' yok: $row", row!!.contains(fragment))
        }
    }

    private fun read(path: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("belge bulunamadı: ${file.absolutePath}", file.isFile)
        return file.readText()
    }

    private companion object {
        const val CLOSED_GATE_HEADING = "### Kapalı test → production kapısı"
        const val PRODUCTION_GATE_HEADING = "### Production kademeli açılım tablosu"
    }
}
