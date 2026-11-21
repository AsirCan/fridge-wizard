package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `backend-deploy.yml`'in ön kontrolünün, dağıtımın **gerçekten kullandığı**
 * sırların tamamını kapsadığını denetler (issue #178).
 *
 * ## Kapının doğduğu kusur
 *
 * Ön kontrol yalnız `GCP_WORKLOAD_IDENTITY_PROVIDER`'a bakıyordu ve iki durumu
 * ayırt ediyordu: hiç kurulmamış / kurulmuş. Üçüncü ve en tehlikeli durum —
 * **yarım kurulmuş** — hiçbir yerde görünmüyordu.
 *
 * Sırlar tek tek elle giriliyor. Provider girilip `LLM_API_KEY_STAGING`
 * unutulduğunda hat sonuna kadar **yeşil** giderdi: imaj dağıtılır, `/health`
 * `ok` döner (sağlık ucu model anahtarına bakmaz), tarif üretimi çalışmaz.
 * Yeşil bir koşu, bozuk bir servis — issue #178'in `success` ≠ `skipped`
 * bulgusuyla aynı aile.
 *
 * ## Kapının denetlediği şey
 *
 * Ön kontrol düzeltildi, ama düzeltme **listedeki adların elle yazılmış**
 * olmasına dayanıyor. Yarın dağıtım adımına yeni bir sır eklenir ve ön kontrol
 * listesine eklenmezse kusur aynen geri gelir — üstelik hiçbir test kırılmadan.
 * Bu kapı o bağı tutuyor: dağıtım işinde geçen her `secrets.X`, ya ön
 * kontrolde **zorunlu** olarak sayılmalı ya da [OPTIONAL] listesinde
 * **gerekçesiyle** yer almalı.
 *
 * `CiTestCoverageTest` ile aynı kalıp ve aynı gerekçe: pipeline'ın kapsamını
 * metin düzeyinde sabitlemek, çünkü kapsam sessizce daralabilen bir şey.
 */
class BackendDeploySecretCoverageTest {

    /**
     * Satır sonları normalize ediliyor: depo Windows'ta CRLF ile checkout
     * ediliyor (`core.autocrlf`), CI'da LF. Normalize edilmeseydi `\n` içeren
     * çapalar yalnız CI'da eşleşir, geliştirici makinesinde kapı **yanlış
     * yere** kırmızıya dönerdi — ve o tür bir kapı, bir dahaki sefere "yine
     * platform farkıdır" diye geçiştirilir.
     */
    private val workflow: String by lazy {
        val file = File("..").resolve(WORKFLOW_PATH)
        assertTrue("workflow bulunamadı: ${file.absolutePath}", file.isFile)
        file.readText().replace("\r\n", "\n")
    }

    /** `deploy` işinin gövdesi: ön kontrol `verify` işinde ve o sayılmamalı. */
    private val deployJob: String by lazy {
        val start = workflow.indexOf(DEPLOY_JOB_ANCHOR)
        assertTrue(
            "'$DEPLOY_JOB_ANCHOR' çapası bulunamadı. İş adı değiştiyse bu kapı " +
                "yanlış bölümü tarar ve sessizce yeşil kalır.",
            start >= 0,
        )
        workflow.substring(start)
    }

    private val preflightStep: String by lazy {
        val start = workflow.indexOf(PREFLIGHT_ANCHOR)
        assertTrue(
            "'$PREFLIGHT_ANCHOR' adımı bulunamadı. Adım adı değiştiyse bu kapı " +
                "boş bir metni tarar ve her sırrı 'kapsanmamış' sayardı.",
            start >= 0,
        )
        val end = workflow.indexOf(DEPLOY_JOB_ANCHOR, start)
        assertTrue("ön kontrol adımı deploy işinden önce gelmeli", end > start)
        workflow.substring(start, end)
    }

    private fun secretsIn(text: String): Set<String> =
        SECRET_REFERENCE.findAll(text).map { it.groupValues[1] }.toSet()

    @Test
    fun `tarayici bozulmadi`() {
        // Ayrıştırıcı bozulursa aşağıdaki test boş kümeyle yeşil kalırdı.
        val used = secretsIn(deployJob)
        assertTrue(
            "Dağıtım işinde hiç sır bulunamadı; `secrets.X` deseni değişmiş olabilir.",
            used.size >= 8,
        )
        assertTrue(
            "Beklenen bir sır dağıtım işinde yok: $used",
            "GCP_PROJECT_ID" in used,
        )
        assertTrue(
            "Ön kontrol adımında hiç sır okunmuyor; adım gövdesi değişmiş olabilir.",
            secretsIn(preflightStep).size >= 8,
        )
    }

    /**
     * Dağıtımın kullandığı her sır ön kontrolde okunmalı — ya zorunlu olarak
     * ya da [OPTIONAL] gerekçesiyle.
     */
    @Test
    fun `dagitimda kullanilan her sir on kontrolde kapsaniyor`() {
        val uncovered = (secretsIn(deployJob) - secretsIn(preflightStep) - OPTIONAL.keys)
            .sorted()

        assertEquals(
            "Şu sırlar dağıtım işinde kullanılıyor ama ön kontrolde denetlenmiyor: " +
                "$uncovered.\nYa 'Dağıtım sırları yapılandırılmış mı' adımının " +
                "REQUIRED listesine eklenmeli ya da bu testteki OPTIONAL listesine " +
                "gerekçesiyle yazılmalı (issue #178). Aksi halde eksik bir sır, " +
                "yeşil bir koşuyla bozuk bir servis üretir.",
            emptyList<String>(),
            uncovered,
        )
    }

    /**
     * [OPTIONAL] listesi **daralmalı, genişlememeli**: dağıtımda artık
     * kullanılmayan bir sır, gerekçesi unutulmuş ölü bir satırdır.
     */
    @Test
    fun `istege bagli listesinde olu satir yok`() {
        val stale = OPTIONAL.keys.filterNot { it in secretsIn(deployJob) }.sorted()

        assertEquals(
            "İsteğe bağlı sır listesinde dağıtımda hiç kullanılmayanlar var: $stale. " +
                "Satır silinmeli.",
            emptyList<String>(),
            stale,
        )
    }

    /**
     * Yarım kurulumun **kırmızıya** döndüğü, metin düzeyinde sabitlenir.
     *
     * Kritik olan `exit 1`: onsuz adım eksikleri yalnız kayda yazar ve koşu
     * yeşil kalır — kapının önlemek istediği şeyin ta kendisi.
     */
    @Test
    fun `yarim kurulum kosuyu kirmiziya boyuyor`() {
        assertTrue(
            "Ön kontrol eksik sır durumunda `::error::` anotasyonu düşürmeli; " +
                "uyarı anotasyonu koşu listesinde görünmüyor (CLAUDE.md).",
            preflightStep.contains("::error::"),
        )
        assertTrue(
            "Ön kontrol eksik sır durumunda `exit 1` ile koşuyu kırmalı. " +
                "Yalnız kayda yazmak, yarım kurulumu yeşil bırakırdı (issue #178).",
            preflightStep.contains("exit 1"),
        )
    }

    /**
     * Hiç sır yokken koşu **kırmızıya dönmemeli**: kurulum henüz yapılmadı ve
     * her merge'i kırmızıya boyamak, kapıyı gürültüye çevirirdi.
     */
    @Test
    fun `hic sir yokken atlama uyari olarak kaliyor`() {
        assertTrue(
            "Hiç sır tanımlı değilken ön kontrol uyarı anotasyonu düşürüp " +
                "atlamalı (ADR-0018 Karar 2 kalıbı).",
            preflightStep.contains("::warning::"),
        )
        assertTrue(
            "`deploy_configured=false` çıktısı korunmalı; `deploy` işi buna bakıyor.",
            preflightStep.contains("deploy_configured=false"),
        )
    }

    private companion object {
        const val WORKFLOW_PATH = ".github/workflows/backend-deploy.yml"

        /** Dağıtım işinin başlangıcı; ön kontrol bundan önce bitiyor. */
        const val DEPLOY_JOB_ANCHOR = "  deploy:\n    name: backend-deploy"

        const val PREFLIGHT_ANCHOR = "- name: Dağıtım sırları yapılandırılmış mı"

        /** `${{ secrets.X }}` ve `secrets.X` kullanımlarını yakalar. */
        val SECRET_REFERENCE = Regex("""secrets\.([A-Z][A-Z0-9_]+)""")

        /**
         * Eksikliğinin **tanımlı bir degrade yolu olan** sırlar.
         *
         * Her satır bir karardır: bu sır yokken dağıtım durmaz, çünkü ne
         * olacağı önceden kararlaştırılmış ve görünür kılınmış.
         */
        val OPTIONAL = mapOf(
            "QUOTA_REDIS_URL_STAGING" to
                "Paylaşılan kota sayacı yoksa kota örnek başına uygulanır; " +
                    "dağıtım uyarı düşürüp `max-instances 1` ile devam eder " +
                    "(issue #82, ADR-0018 Karar 5).",
            "QUOTA_REDIS_URL_PROD" to
                "Aynı degrade yolu production için (issue #82, ADR-0018 Karar 5).",
            "QUOTA_KEY_SALT_STAGING" to
                "Sayaç adresi yoksa tuzun tek başına anlamı yok; sayaç " +
                    "yapılandırıldığında `/health` `quotaMode` smoke testi " +
                    "erişimi zaten doğruluyor.",
            "QUOTA_KEY_SALT_PROD" to
                "Aynı gerekçe production için.",
            "ACCOUNT_ID_SALT_STAGING" to
                "Google ile giriş isteğe bağlıdır (issue #103, ADR-0021); " +
                    "`GOOGLE_WEB_CLIENT_ID_STAGING` ile birlikte tanımlanmazsa " +
                    "yalnız hesap yolu kapalı kalır, yalnız biri tanımlıysa " +
                    "sunucu açılışı reddeder (issue #231).",
            "ACCOUNT_ID_SALT_PROD" to
                "Aynı gerekçe production için (issue #103, #231).",
        )
    }
}
