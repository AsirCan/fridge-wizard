package com.fridgewizard.app.architecture

import com.fridgewizard.app.data.image.AndroidImageEncoder
import com.fridgewizard.app.data.remote.dto.ReportRequestDto
import com.fridgewizard.app.data.remote.dto.ReportedRecipeDto
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.shared.contract.ReportRequestLimits
import java.io.File
import kotlinx.serialization.descriptors.SerialDescriptor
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
 * Denetlenen yalnız makine-doğrulanabilir iddialar: sabit eşleşmeleri, izleme
 * SDK yokluğu, manifest izin listesi, hesapsızlık beyanları ve kamera
 * fotoğraflarının diske yazılmadan bellekte işlenmesi (issue #9, #234).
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

    /**
     * Gizlilik politikası (TR/EN), Data Safety ve mağaza kaydı CAMERA satırı
     * fotoğrafın **cihazda bile kaydedilmediğini, yalnızca bellekte işlendiğini**
     * söylüyor (issue #234).
     *
     * Bu kapı:
     * 1. Yorum satırlarını sıyırarak CameraX dosya-yazma API'lerinin tüm üretim
     *    kodundan dışlandığını doğrular (yorumda geçen sembol yanlış kırmızı
     *    vermez).
     * 2. Kamera, tanıma ve görsel kodlama hattında `FileOutputStream`,
     *    `File(cacheDir, …)`, `writeBytes`, `createTempFile`, `takePicture(File…)`
     *    gibi doğrudan diske yazım yollarının bulunmadığını denetler.
     * 3. Kamera paketinin bellek içi `OnImageCapturedCallback` kullandığını ve
     *    TR/EN gizlilik politikaları ile Data Safety + mağaza metnindeki
     *    "cihazda bile kaydedilmez" taahhütlerinin kodla tutarlı kaldığını sabitler.
     */
    @Test
    fun `kamera fotografi diske yazilmiyor`() {
        val mainSourceRoot = repoRoot.resolve("app/src/main/java")
        assertTrue("ana kaynak dizini bulunamadı: ${mainSourceRoot.absolutePath}", mainSourceRoot.isDirectory)

        val kotlinFiles = mainSourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()
        assertTrue("taranacak Kotlin kaynağı bulunamadı", kotlinFiles.size >= 10)

        val diskCaptureHits = kotlinFiles.flatMap { file ->
            val relativePath = file.relativeTo(repoRoot).path.replace('\\', '/')
            val isPhotoPipeline = isPhotoPipelinePath(relativePath)
            findDiskCaptureViolations(
                kotlinSource = file.readText(),
                checkPhotoPipelineDiskIo = isPhotoPipeline,
            ).map { violation -> "$relativePath: $violation" }
        }
        assertTrue(
            "Gizlilik politikası fotoğrafın diske hiç yazılmadığını söylüyor ama " +
                "diske yazım kalıbı bulundu: $diskCaptureHits.\n" +
                "Fotoğraf bellekte (`OnImageCapturedCallback`) işlenmeli ya da politika + " +
                "Data Safety + mağaza metni önce güncellenmelidir (issue #234).",
            diskCaptureHits.isEmpty(),
        )

        val cameraDir = mainSourceRoot.resolve("com/fridgewizard/app/presentation/camera")
        assertTrue("kamera paketi bulunamadı: ${cameraDir.absolutePath}", cameraDir.isDirectory)
        val usesInMemoryCallback = cameraDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .any { usesInMemoryCaptureCallback(it.readText()) }
        assertTrue(
            "Kamera paketi bellek içi `OnImageCapturedCallback` kullanmıyor; kapı boşa düşmüş olabilir (issue #234).",
            usesInMemoryCallback,
        )

        // Tüm gizlilik belgeleri "cihazda bile kaydedilmez / yalnız bellekte" beyanını korumalı.
        val gizlilikTr = normalizeWhitespace(repoRoot.resolve("docs/gizlilik-politikasi.md").readText())
        listOf(
            "ne cihazda ne sunucuda kaydedilir",
            "dosya olarak kaydedilmez",
            "Fotoğrafınız hiçbir aşamada kaydedilmez.",
            "Ne cihazda, ne sunucumuzda.",
        ).forEach { phrase ->
            assertTrue(
                "docs/gizlilik-politikasi.md içinde '$phrase' ifadesi bulunamadı (issue #234).",
                gizlilikTr.contains(phrase, ignoreCase = true),
            )
        }

        val privacyEn = normalizeWhitespace(repoRoot.resolve("docs/privacy-policy.md").readText())
        listOf(
            "Photos are never stored.",
            "neither on your device nor on our servers",
            "no file is written",
            "Your photo is never stored",
            "Stored nowhere",
        ).forEach { phrase ->
            assertTrue(
                "docs/privacy-policy.md içinde '$phrase' ifadesi bulunamadı (issue #234).",
                privacyEn.contains(phrase, ignoreCase = true),
            )
        }

        val dataSafety = repoRoot.resolve("docs/data-safety.md")
        assertTrue("docs/data-safety.md bulunamadı", dataSafety.isFile)
        assertTrue(
            "docs/data-safety.md bellek içi işleme ifadesini taşımalı (issue #234).",
            normalizeWhitespace(dataSafety.readText()).contains("diske hiç yazılmadan", ignoreCase = true),
        )
        val storeListing = repoRoot.resolve("docs/store-listing.md")
        assertTrue("docs/store-listing.md bulunamadı", storeListing.isFile)
        assertTrue(
            "docs/store-listing.md CAMERA satırı bellek içi davranışla tutarlı olmalı (issue #234).",
            normalizeWhitespace(storeListing.readText()).contains("bellekte tutulur, saklanmaz", ignoreCase = true),
        )
    }

    /**
     * Kamera gizlilik kapısının öz-denetimi: yorumlardaki semboller yanlış kırmızı
     * üretmemeli, gerçek diske yazım girişimleri ise yakalanmalıdır (issue #234).
     */
    @Test
    fun `kamera disk yazimi kapisi yorumlari yok sayar gercek yazimi yakalar`() {
        val commentsOnly = """
            // OutputFileOptions ve OnImageSavedCallback artik kullanilmiyor.
            /* FileOutputStream(File(cacheDir, "shot.jpg")) /* ic ice yorum */ */
            class CameraScreen {
                fun capture() = "OnImageCapturedCallback"
            }
        """.trimIndent()
        assertEquals(
            "yorum içi semboller yanlış kırmızı üretmemeli",
            emptyList<String>(),
            findDiskCaptureViolations(commentsOnly, checkPhotoPipelineDiskIo = true),
        )

        val directFileStream = """
            fun save(cacheDir: java.io.File, bytes: ByteArray) {
                val out = FileOutputStream(File(cacheDir, "shot.jpg"))
                out.write(bytes)
            }
        """.trimIndent()
        val streamHits = findDiskCaptureViolations(directFileStream, checkPhotoPipelineDiskIo = true)
        assertTrue("FileOutputStream yakalanmalı: $streamHits", streamHits.any { it.contains("FileOutputStream") })
        assertTrue("File(...) yakalanmalı: $streamHits", streamHits.any { it.contains("File(") })
        assertTrue("cacheDir yakalanmalı: $streamHits", streamHits.any { it.contains("cacheDir") })

        val outputOptionsCapture = """
            fun snap(capture: ImageCapture, file: File) {
                val opts = ImageCapture.OutputFileOptions.Builder(file).build()
                capture.takePicture(opts, executor, callback)
            }
        """.trimIndent()
        val optionsHits = findDiskCaptureViolations(outputOptionsCapture, checkPhotoPipelineDiskIo = false)
        assertTrue("OutputFileOptions yakalanmalı: $optionsHits", "OutputFileOptions" in optionsHits)

        val takePictureFile = """
            fun snap(capture: ImageCapture, target: File) {
                capture.takePicture(File("shot.jpg"), executor, cb)
            }
        """.trimIndent()
        val fileTakeHits = findDiskCaptureViolations(takePictureFile, checkPhotoPipelineDiskIo = true)
        assertTrue("takePicture(File…) yakalanmalı: $fileTakeHits", fileTakeHits.any { it.contains("takePicture") })

        // Genişletilen diske yazım kalıpları: Files/Path, openOutputStream,
        // MediaStore, noBackupFilesDir, codeCacheDir ve outputStream().
        val extendedDiskIo = """
            import java.nio.file.Files
            import java.nio.file.Paths
            fun leak(context: Context, uri: Uri, bytes: ByteArray, file: File) {
                Files.write(Paths.get("shot.jpg"), bytes)
                val p = Path.of("shot2.jpg")
                context.contentResolver.openOutputStream(uri)?.write(bytes)
                val col = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val a = context.noBackupFilesDir
                val b = context.codeCacheDir
                file.outputStream().use { it.write(bytes) }
            }
        """.trimIndent()
        val extendedHits = findDiskCaptureViolations(extendedDiskIo, checkPhotoPipelineDiskIo = true)
        assertTrue("java.nio.file yakalanmalı: $extendedHits", extendedHits.any { it.contains("java.nio.file") })
        assertTrue("Files.* yakalanmalı: $extendedHits", extendedHits.any { it.contains("Files.*") })
        assertTrue("Path yakalanmalı: $extendedHits", extendedHits.any { it == "Path" })
        assertTrue("openOutputStream yakalanmalı: $extendedHits", extendedHits.any { it.contains("openOutputStream") })
        assertTrue("MediaStore yakalanmalı: $extendedHits", extendedHits.any { it.contains("MediaStore") })
        assertTrue("noBackupFilesDir/codeCacheDir yakalanmalı: $extendedHits", extendedHits.any { it.contains("cacheDir/filesDir") })
        assertTrue("outputStream() yakalanmalı: $extendedHits", extendedHits.any { it.contains("outputStream(") })

        val noBackupOnly = "fun leak(c: Context) = c.noBackupFilesDir"
        assertTrue(
            "noBackupFilesDir tek başına yakalanmalı",
            findDiskCaptureViolations(noBackupOnly, checkPhotoPipelineDiskIo = true).isNotEmpty(),
        )
        val codeCacheOnly = "fun leak(c: Context) = c.codeCacheDir"
        assertTrue(
            "codeCacheDir tek başına yakalanmalı",
            findDiskCaptureViolations(codeCacheOnly, checkPhotoPipelineDiskIo = true).isNotEmpty(),
        )

        // Fotoğraf hattı kapsamı: RemoteIngredientRecognitionRepository ve domain dahil olmalı.
        assertTrue(
            isPhotoPipelinePath(
                "app/src/main/java/com/fridgewizard/app/data/repository/RemoteIngredientRecognitionRepository.kt",
            ),
        )
        assertTrue(
            isPhotoPipelinePath(
                "app/src/main/java/com/fridgewizard/app/domain/repository/CapturedPhotoStore.kt",
            ),
        )
        assertFalse(
            isPhotoPipelinePath(
                "app/src/main/java/com/fridgewizard/app/data/local/AppDatabase.kt",
            ),
        )

        // Pozitif geri çağrı kontrolü dize değişmezlerine ve yorumlara kanmamalı.
        assertFalse(
            "dize değişmezindeki OnImageCapturedCallback yeterli sayılmamalı",
            usesInMemoryCaptureCallback(commentsOnly),
        )
        val rawStringOnly = "val name = \"\"\"OnImageCapturedCallback\"\"\""
        assertFalse(
            "ham dize değişmezindeki OnImageCapturedCallback yeterli sayılmamalı",
            usesInMemoryCaptureCallback(rawStringOnly),
        )
        val realCallback = "val cb = object : ImageCapture.OnImageCapturedCallback() {}"
        assertTrue(
            "gerçek OnImageCapturedCallback kullanımı tanınmalı",
            usesInMemoryCaptureCallback(realCallback),
        )
    }

    /**
     * AI içerik bildirimi (`POST /api/v1/reports`, issue #235, ADR-0025) gizlilik
     * kapısı:
     * 1. İstemci [ReportRequestDto] ve sunucu `ReportRequest` tel sözleşmesi
     *    yalnızca izinli anonim alanları taşır (`ingredients`, `allergens`,
     *    `dietTags`, `userId`, `subject`, `accountId`, `deviceId` bulunmaz).
     * 2. Saklama süresi (`90` gün), yorum sınırı (`500` karakter) ve saatlik
     *    hız sınırı (`10`) TR/EN gizlilik politikaları ile `docs/data-safety.md`
     *    içinde kod sabitleriyle birebir örtüşür.
     */
    @Test
    fun `ai icerik bildirimi anonimlik ve saklama iddialari kodla uyumlu`() {
        val allowedTopLevelFields = setOf(
            "reason",
            "comment",
            "promptVersion",
            "schemaVersion",
            "language",
            "recipe",
        )
        val forbiddenIdentityOrInputFields = setOf(
            "ingredients",
            "userIngredients",
            "fridgeIngredients",
            "allergens",
            "dietTags",
            "cuisine",
            "userId",
            "subject",
            "sub",
            "accountId",
            "deviceId",
            "email",
            "ip",
            "ipAddress",
        )

        val clientTopLevelFields = descriptorFieldNames(ReportRequestDto.serializer().descriptor)
        assertEquals(
            "ReportRequestDto yalnızca anonim bildirim alanlarını taşımalı (issue #235). " +
                "Yeni alan eklendiyse önce gizlilik politikası ve ADR-0025 güncellenmeli.",
            allowedTopLevelFields,
            clientTopLevelFields,
        )
        assertEquals(
            "ReportRequestDto kullanıcı girdisi veya kimlik alanı taşıyamaz",
            emptySet<String>(),
            clientTopLevelFields intersect forbiddenIdentityOrInputFields,
        )

        val allowedRecipeFields = setOf(
            "title",
            "description",
            "ingredients",
            "steps",
            "allergenWarnings",
        )
        assertEquals(
            "ReportedRecipeDto yalnızca bildirilen AI tarif metnini taşımalı (issue #235).",
            allowedRecipeFields,
            descriptorFieldNames(ReportedRecipeDto.serializer().descriptor),
        )

        val backendReportDtos = repoRoot.resolve(
            "backend/src/main/kotlin/com/fridgewizard/backend/contract/ReportDtos.kt",
        )
        assertTrue("Sunucu ReportDtos.kt bulunamadı: ${backendReportDtos.absolutePath}", backendReportDtos.isFile)
        val backendDtoCode = stripKotlinComments(backendReportDtos.readText())
        val backendReportRequestBody = backendDtoCode
            .substringAfter("data class ReportRequest(", missingDelimiterValue = "")
            .substringBefore(")", missingDelimiterValue = "")
        val backendTopLevelFields = Regex("""val\s+(\w+)\s*:""")
            .findAll(backendReportRequestBody)
            .map { it.groupValues[1] }
            .toSet()
        assertEquals(
            "Sunucu ReportRequest alanları istemci ReportRequestDto ile birebir aynı olmalı (issue #235).",
            allowedTopLevelFields,
            backendTopLevelFields,
        )

        val reportClaims = mapOf(
            "bildirim saklama süresi (gün)" to ReportRequestLimits.RETENTION_DAYS.toString(),
            "bildirim yorum sınırı (karakter)" to ReportRequestLimits.MAX_COMMENT_LENGTH.toString(),
            "bildirim saatlik hız sınırı" to ReportRequestLimits.MAX_REPORTS_PER_HOUR.toString(),
        )
        val dataSafetyText = repoRoot.resolve("docs/data-safety.md").readText()
        val docs = policies + listOf("docs/data-safety.md" to dataSafetyText)
        docs.forEach { (path, text) ->
            reportClaims.forEach { (label, value) ->
                assertTrue(
                    "$path içinde '$label' için $value geçmiyor (issue #235).",
                    text.contains(value),
                )
            }
        }

        // 90 gün sunucuda saklanan AI içerik bildirimi varken politikalar
        // "sunucuda hiçbir kayıt tutulmaz" gibi mutlak cümleler taşıyamaz.
        val policyTrNormalized = normalizeWhitespace(repoRoot.resolve("docs/gizlilik-politikasi.md").readText())
        FORBIDDEN_ZERO_SERVER_STORAGE_CLAIMS_TR.forEach { claim ->
            assertFalse(
                "docs/gizlilik-politikasi.md hâlâ \"$claim\" diyor ama AI içerik " +
                    "bildirimleri sunucuda 90 gün saklanıyor (issue #235). Bildirim " +
                    "istisnası açıkça anılmalı.",
                policyTrNormalized.contains(claim, ignoreCase = true),
            )
        }
        val policyEnNormalized = normalizeWhitespace(repoRoot.resolve("docs/privacy-policy.md").readText())
        FORBIDDEN_ZERO_SERVER_STORAGE_CLAIMS_EN.forEach { claim ->
            assertFalse(
                "docs/privacy-policy.md hâlâ \"$claim\" diyor ama AI içerik " +
                    "bildirimleri sunucuda 90 gün saklanıyor (issue #235). Bildirim " +
                    "istisnası açıkça anılmalı.",
                policyEnNormalized.contains(claim, ignoreCase = true),
            )
        }

        // Play Veri Güvenliği'nde anonimleştirme istisnası yalnızca paylaşım içindir;
        // 90 gün saklanan bildirim kaydı toplanan veri olarak beyan edilmelidir.
        val dataSafetyNormalized = normalizeWhitespace(dataSafetyText)
        FORBIDDEN_ANONYMITY_EXEMPTION_CLAIMS.forEach { claim ->
            assertFalse(
                "docs/data-safety.md savunulamaz anonimlik istisnası taşıyor: \"$claim\" (issue #235).",
                dataSafetyNormalized.contains(claim, ignoreCase = true),
            )
        }
        assertTrue(
            "docs/data-safety.md AI içerik bildirimini 'Uygulama etkinliği → Diğer kullanıcı " +
                "tarafından oluşturulan içerik' olarak beyan etmeli (issue #235).",
            dataSafetyNormalized.contains(
                "Uygulama etkinliği → Diğer kullanıcı tarafından oluşturulan içerik",
            ),
        )
    }

    private fun descriptorFieldNames(descriptor: SerialDescriptor): Set<String> =
        (0 until descriptor.elementsCount).map(descriptor::getElementName).toSet()

    /** Kaynaktaki `const val <ad> = <sayı>` değerini okur. */
    private fun constantFromSource(path: String, name: String): String {
        val file = repoRoot.resolve(path)
        assertTrue("kaynak bulunamadı: ${file.absolutePath}", file.isFile)
        val match = Regex("""const val $name = (\d+)""").find(file.readText())
        assertTrue("$name sabiti $path içinde bulunamadı", match != null)
        return match!!.groupValues[1]
    }

    private fun normalizeWhitespace(text: String): String =
        text.replace(WHITESPACE_RUN, " ")

    private fun isPhotoPipelinePath(relativePath: String): Boolean =
        PHOTO_PIPELINE_PREFIXES.any { relativePath.startsWith(it) }

    private fun usesInMemoryCaptureCallback(kotlinSource: String): Boolean =
        stripKotlinComments(kotlinSource, stripStringLiterals = true)
            .contains("OnImageCapturedCallback")

    /**
     * Kotlin tek satır ve iç içe blok yorumlarını sıyırır;
     * [stripStringLiterals] `true` ise dize ve karakter değişmezlerinin
     * içeriklerini de ayıklar.
     */
    private fun stripKotlinComments(
        source: String,
        stripStringLiterals: Boolean = false,
    ): String {
        val out = StringBuilder(source.length)
        var i = 0
        var blockCommentDepth = 0
        var inLineComment = false
        var inString = false
        var inRawString = false
        var inChar = false

        while (i < source.length) {
            val c = source[i]
            val next = if (i + 1 < source.length) source[i + 1] else '\u0000'
            when {
                inLineComment -> {
                    if (c == '\n') {
                        inLineComment = false
                        out.append('\n')
                    }
                    i++
                }
                blockCommentDepth > 0 -> {
                    if (c == '/' && next == '*') {
                        blockCommentDepth++
                        i += 2
                    } else if (c == '*' && next == '/') {
                        blockCommentDepth--
                        out.append(' ')
                        i += 2
                    } else {
                        if (c == '\n') out.append('\n')
                        i++
                    }
                }
                inRawString -> {
                    if (c == '"' && next == '"' && i + 2 < source.length && source[i + 2] == '"') {
                        out.append("\"\"\"")
                        inRawString = false
                        i += 3
                    } else {
                        if (!stripStringLiterals) out.append(c)
                        i++
                    }
                }
                inString -> {
                    if (c == '\\' && i + 1 < source.length) {
                        if (!stripStringLiterals) {
                            out.append(c)
                            out.append(next)
                        }
                        i += 2
                    } else {
                        if (c == '"') {
                            out.append(c)
                            inString = false
                        } else if (!stripStringLiterals) {
                            out.append(c)
                        }
                        i++
                    }
                }
                inChar -> {
                    if (c == '\\' && i + 1 < source.length) {
                        if (!stripStringLiterals) {
                            out.append(c)
                            out.append(next)
                        }
                        i += 2
                    } else {
                        if (c == '\'') {
                            out.append(c)
                            inChar = false
                        } else if (!stripStringLiterals) {
                            out.append(c)
                        }
                        i++
                    }
                }
                c == '/' && next == '/' -> {
                    inLineComment = true
                    i += 2
                }
                c == '/' && next == '*' -> {
                    blockCommentDepth = 1
                    i += 2
                }
                c == '"' && next == '"' && i + 2 < source.length && source[i + 2] == '"' -> {
                    out.append("\"\"\"")
                    inRawString = true
                    i += 3
                }
                c == '"' -> {
                    out.append(c)
                    inString = true
                    i++
                }
                c == '\'' -> {
                    out.append(c)
                    inChar = true
                    i++
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun findDiskCaptureViolations(
        kotlinSource: String,
        checkPhotoPipelineDiskIo: Boolean,
    ): List<String> {
        val code = stripKotlinComments(kotlinSource)
        val hits = mutableListOf<String>()
        FORBIDDEN_DISK_CAPTURE_SYMBOLS.forEach { symbol ->
            if (code.contains(symbol)) {
                hits += symbol
            }
        }
        if (checkPhotoPipelineDiskIo) {
            FORBIDDEN_PHOTO_PIPELINE_DISK_PATTERNS.forEach { (label, pattern) ->
                if (pattern.containsMatchIn(code)) {
                    hits += label
                }
            }
        }
        return hits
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

        /**
         * 90 gün sunucuda saklanan AI içerik bildirimi (issue #235, ADR-0025)
         * varken Türkçe gizlilik politikasında bulunamayacak mutlak "sunucuda
         * hiçbir veri saklanmaz" iddiaları.
         */
        val FORBIDDEN_ZERO_SERVER_STORAGE_CLAIMS_TR = listOf(
            "Sunucuda kalıcı kullanıcı verisi tutulmaz.",
            "Silinecek kalıcı bir kaydınız yoktur",
            "Sunucuda kalıcı kullanıcı verisi tutulmadığı için",
        )

        /**
         * 90 gün sunucuda saklanan AI içerik bildirimi (issue #235, ADR-0025)
         * varken İngilizce gizlilik politikasında bulunamayacak mutlak iddialar.
         */
        val FORBIDDEN_ZERO_SERVER_STORAGE_CLAIMS_EN = listOf(
            "No persistent user data is kept on the server.",
            "there is no persistent record to delete",
            "Because no persistent user data is kept on the server",
        )

        /**
         * Google Play Veri Güvenliği'nde anonimleştirme istisnası yalnızca
         * paylaşım beyanı içindir; toplama beyanını kaldırmak için kullanılamaz.
         */
        val FORBIDDEN_ANONYMITY_EXEMPTION_CLAIMS = listOf(
            "anonim veriler \"veri toplama\" beyanı gerektirmez",
            "bu nedenle özet cevap değişmez",
            "Uygulama kullanıcı verisi toplamıyor ve paylaşmıyor.",
        )

        val PERMISSION = Regex("""<uses-permission android:name="([^"]+)"""")
        val WHITESPACE_RUN = Regex("""\s+""")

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

        /**
         * Kamera fotoğrafını diske yazan CameraX sembolleri (issue #234).
         * Üretim kodunda geçmeleri, politikanın "ne cihazda, ne sunucumuzda"
         * taahhüdüyle doğrudan çelişir.
         */
        val FORBIDDEN_DISK_CAPTURE_SYMBOLS = listOf(
            "OutputFileOptions",
            "OnImageSavedCallback",
        )

        /** Fotoğraf yakalama/kodlama/tanıma hattının kaynak dizinleri (issue #234). */
        val PHOTO_PIPELINE_PREFIXES = listOf(
            "app/src/main/java/com/fridgewizard/app/presentation/camera/",
            "app/src/main/java/com/fridgewizard/app/presentation/recognition/",
            "app/src/main/java/com/fridgewizard/app/data/image/",
            "app/src/main/java/com/fridgewizard/app/data/session/InMemoryCapturedPhotoStore.kt",
            "app/src/main/java/com/fridgewizard/app/data/repository/RemoteIngredientRecognitionRepository.kt",
            "app/src/main/java/com/fridgewizard/app/domain/",
        )

        /** Kamera/tanıma/kodlama hattında diske yazım anlamına gelen API kalıpları. */
        val FORBIDDEN_PHOTO_PIPELINE_DISK_PATTERNS = listOf(
            "FileOutputStream" to Regex("""\bFileOutputStream\b"""),
            "FileWriter" to Regex("""\bFileWriter\b"""),
            "openFileOutput(" to Regex("""\bopenFileOutput\s*\("""),
            "openOutputStream(" to Regex("""\bopenOutputStream\s*\("""),
            "outputStream(" to Regex("""\boutputStream\s*\("""),
            "createTempFile(" to Regex("""\bcreateTempFile\s*\("""),
            "writeBytes(" to Regex("""\bwriteBytes\s*\("""),
            "writeText(" to Regex("""\bwriteText\s*\("""),
            "cacheDir/filesDir" to Regex("""\b(?:externalCacheDir|cacheDir|codeCacheDir|filesDir|noBackupFilesDir|getExternalFilesDir)\b"""),
            "MediaStore" to Regex("""\bMediaStore\b"""),
            "java.nio.file/kotlin.io.path" to Regex("""\b(?:java\.nio\.file|kotlin\.io\.path)\b"""),
            "Files.*" to Regex("""\bFiles\s*\."""),
            "Path" to Regex("""\b(?:Paths\s*\.\s*get|Path\s*\.\s*of|Path)\s*\("""),
            "File(" to Regex("""\bFile\s*\("""),
            "takePicture(File…)" to Regex("""\btakePicture\s*\([^)]*\bFile\b"""),
        )
    }
}
