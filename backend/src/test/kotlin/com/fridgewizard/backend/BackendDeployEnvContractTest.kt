package com.fridgewizard.backend

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `:backend` kaynaklarının okuduğu ortam değişkeni anahtar kümesi ile
 * `.github/workflows/backend-deploy.yml` içindeki `env.json` anahtar kümesini
 * ve `_PROD`/`_STAGING` bağlama sözleşmesini doğrulayan test (issue #231).
 *
 * ## Kapının doğduğu kusur
 *
 * `gcloud run deploy --env-vars-file`, Cloud Run servisinin ortam
 * değişkenlerinin **tamamını** dosyadakiyle değiştirir; dosyada olmayan her
 * değişken her dağıtımda silinir. Backend'e sonradan eklenen beş değişken
 * (`GOOGLE_WEB_CLIENT_ID`, `ACCOUNT_ID_SALT`, `ACCOUNT_QUOTA_REQUESTS`,
 * `LLM_DAILY_REQUEST_LIMIT`, `LLM_THINKING_BUDGET`) `env.json`'a işlenmemişti
 * ve `ANDROID_PACKAGE_NAME` her iki ortamda sabit `com.fridgewizard.app`
 * olarak kalmıştı.
 *
 * Ayrıca `${{ env == 'production' && X_PROD || X_STAGING }}` deseni GitHub
 * Actions'ta `X_PROD` boş olduğunda production'a sessizce `X_STAGING` değerini
 * geçirerek fail-closed kapılarını atlatır.
 *
 * Bu test `backend-verify` işinde (`./gradlew :shared:test :backend:test`)
 * dağıtımdan önce koşar: backend kaynaklarında okunan her ortam değişkeni ya
 * `env.json` içinde yer almalı ya da [DELIBERATELY_OMITTED_FROM_ENV_JSON]
 * izin listesinde gerekçesiyle kayıtlı olmalıdır.
 */
class BackendDeployEnvContractTest {

    private val repoRoot: File by lazy {
        val parent = File("..")
        if (parent.resolve(WORKFLOW_PATH).isFile) parent else File(".")
    }

    private val workflow: String by lazy {
        val file = repoRoot.resolve(WORKFLOW_PATH)
        assertTrue("workflow bulunamadı: ${file.absolutePath}", file.isFile)
        file.readText().replace("\r\n", "\n")
    }

    private val backendSourceFiles: List<File> by lazy {
        val root = repoRoot.resolve(BACKEND_MAIN_DIR)
        assertTrue("backend kaynak dizini bulunamadı: ${root.absolutePath}", root.isDirectory)
        root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()
    }

    /** Backend üretim kaynaklarında okunan tüm ortam değişkeni adları. */
    private val backendEnvKeys: Set<String> by lazy {
        val sources = backendSourceFiles.map { it.readText().replace("\r\n", "\n") }
        val globalConstants = sources.fold(emptyMap<String, String>()) { acc, src ->
            acc + extractConstantsFromSourceText(src)
        }
        sources
            .flatMap { extractEnvKeysFromSourceText(it, externalConstants = globalConstants) }
            .toSet()
    }

    /** `Cloud Run'a dağıt` adımının metni. */
    private val cloudRunDeployStep: String by lazy {
        extractCloudRunDeployStep(workflow)
    }

    /** Python betiğinin (`is_prod`, `pick_env` ve `env = { ... }`) gövdesi. */
    private val envJsonPythonScript: String by lazy {
        extractEnvJsonPythonScript(cloudRunDeployStep)
    }

    /** Python betiğindeki `env = { ... }` sözlüğünün gövdesi. */
    private val envJsonDictBody: String by lazy {
        extractEnvJsonDictBody(cloudRunDeployStep)
    }

    /** `env.json` içine yazılan ortam değişkeni anahtarları. */
    private val deployEnvJsonKeys: Set<String> by lazy {
        parseEnvJsonKeys(workflow)
    }

    @Test
    fun `tarayici bozulmadi`() {
        assertTrue(
            "Backend kaynak dosyaları okunamadı: ${backendSourceFiles.size}",
            backendSourceFiles.size >= 20,
        )
        assertTrue(
            "Backend ortam değişkeni okumaları ayrıştırılamadı: $backendEnvKeys",
            backendEnvKeys.size >= 25,
        )
        assertTrue(
            "env.json anahtarları ayrıştırılamadı: $deployEnvJsonKeys",
            deployEnvJsonKeys.size >= 18,
        )
    }

    @Test
    fun `backendin okudugu her ortam degiskeni env_json icinde veya gerekceli izin listesinde`() {
        val missing = findMissingFromEnvJson(
            backendKeys = backendEnvKeys,
            envJsonKeys = deployEnvJsonKeys,
            allowedOmissions = DELIBERATELY_OMITTED_FROM_ENV_JSON.keys,
        )

        assertEquals(
            "Backend kaynaklarında okunan şu ortam değişkenleri `backend-deploy.yml` " +
                "içindeki `env.json` sözlüğünde yok: $missing.\n" +
                "`gcloud run deploy --env-vars-file` dosyada olmayan her değişkeni " +
                "her dağıtımda siler (issue #231). Değişkeni ya `env.json`'a ekleyin " +
                "ya da yalnız yerel/test amaçlıysa bu testteki " +
                "DELIBERATELY_OMITTED_FROM_ENV_JSON listesine gerekçesiyle yazın.",
            emptyList<String>(),
            missing,
        )
    }

    /**
     * Kabul ölçütü: sözleşme testinin bilinçli bir eksiltmeyle kırmızıya
     * döndüğü gerçek kaynak tarayıcısı + gerçek workflow `env.json`
     * ayrıştırıcısı üzerinden gösterilmelidir.
     */
    @Test
    fun `bilincli eksiltmede sozlesme testi kirmiziya doner`() {
        val inSourceRequiredKeys = (REQUIRED_FIVE_KEYS - FORWARD_DECLARED_IN_ENV_JSON.keys).sorted()
        assertTrue("Kaynakta okunan zorunlu anahtar listesi boş olmamalı", inSourceRequiredKeys.isNotEmpty())

        inSourceRequiredKeys.forEach { keyToRemove ->
            assertTrue(
                "'$keyToRemove' yapay ekleme olmadan gerçek kaynak tarayıcısı tarafından bulunmalıydı",
                keyToRemove in backendEnvKeys,
            )
            val mutatedWorkflow = removeEnvJsonKeyLine(workflow, keyToRemove)
            val mutatedEnvJsonKeys = parseEnvJsonKeys(mutatedWorkflow)
            assertFalse(
                "'$keyToRemove' mutasyonlu workflow'da ayrıştırılmamalıydı",
                keyToRemove in mutatedEnvJsonKeys,
            )

            val detected = findMissingFromEnvJson(
                backendKeys = backendEnvKeys,
                envJsonKeys = mutatedEnvJsonKeys,
                allowedOmissions = DELIBERATELY_OMITTED_FROM_ENV_JSON.keys,
            )
            assertEquals(
                "'$keyToRemove' workflow metnindeki env.json'dan çıkarıldığında gerçek ayrıştırıcı bunu yakalamalıydı",
                listOf(keyToRemove),
                detected,
            )
        }

        FORWARD_DECLARED_IN_ENV_JSON.keys.sorted().forEach { keyToRemove ->
            val mutatedWorkflow = removeEnvJsonKeyLine(workflow, keyToRemove)
            val mutatedEnvJsonKeys = parseEnvJsonKeys(mutatedWorkflow)
            assertEquals(
                "Önceden tanımlanan '$keyToRemove' workflow metninden çıkarıldığında yakalanmalıydı",
                listOf(keyToRemove),
                (REQUIRED_FIVE_KEYS - mutatedEnvJsonKeys).sorted(),
            )
        }

        val syntheticSource = """
            private const val SYNTHETIC_CONST: String = "UNWIRED_SYNTHETIC_CONST_KEY"
            fun readSynthetic(env: Map<String, String>) {
                env["UNWIRED_SYNTHETIC_DIRECT_KEY"]
                env.getOrDefault(SYNTHETIC_CONST, "0")
            }
        """.trimIndent()
        val detectedFromSyntheticSource = findMissingFromEnvJson(
            backendKeys = backendEnvKeys + extractEnvKeysFromSourceText(syntheticSource),
            envJsonKeys = parseEnvJsonKeys(workflow),
            allowedOmissions = DELIBERATELY_OMITTED_FROM_ENV_JSON.keys,
        )
        assertEquals(
            "Gerçek tarayıcıdan gelen ve env.json'da olmayan yeni anahtarlar yakalanmalıydı",
            listOf("UNWIRED_SYNTHETIC_CONST_KEY", "UNWIRED_SYNTHETIC_DIRECT_KEY"),
            detectedFromSyntheticSource,
        )

        val removedAllowlistKey = "FRIDGE_WIZARD_API_KEY"
        val detectedWithoutAllowlist = findMissingFromEnvJson(
            backendKeys = backendEnvKeys,
            envJsonKeys = parseEnvJsonKeys(workflow),
            allowedOmissions = DELIBERATELY_OMITTED_FROM_ENV_JSON.keys - removedAllowlistKey,
        )
        assertEquals(
            "İzin listesinden çıkarılan anahtar yakalanmalıydı",
            listOf(removedAllowlistKey),
            detectedWithoutAllowlist,
        )
    }

    /**
     * Kaynak tarayıcısının tip ekli sabit tanımlarını (`const val K: String = "..."`)
     * ve `getOrDefault`, `getOrElse`, `getValue`, `containsKey`, `System.getenv()[...]`
     * gibi alternatif okuma biçimlerini yakaladığını ve yorumları dışladığını doğrular.
     */
    @Test
    fun `kaynak tarayicisi tip ekli sabitleri ve alternatif okuma bicimlerini yakalar`() {
        val sampleSource = """
            package com.fridgewizard.backend.sample

            object Holder {
                const val QUALIFIED_CONST_KEY: String = "QUALIFIED_CONST_ENV"
            }

            private const val TYPED_KEY: String = "TYPED_CONST_ENV"
            private const val TYPED_DEFAULT_KEY: String = "TYPED_GET_OR_DEFAULT_ENV"
            private val NULLABLE_TYPED_KEY: String? = "NULLABLE_TYPED_CONST_ENV"

            // env["LINE_COMMENTED_ENV"]
            /* env["BLOCK_COMMENTED_ENV"] */
            fun readAll(env: Map<String, String>) {
                val a = env[TYPED_KEY]
                val b = env.getOrDefault(TYPED_DEFAULT_KEY, "42")
                val c = env.getOrDefault("DIRECT_GET_OR_DEFAULT_ENV", "0")
                val d = env.getOrElse("DIRECT_GET_OR_ELSE_ENV") { "fallback" }
                val e = env.getValue("DIRECT_GET_VALUE_ENV")
                val f = env.containsKey("DIRECT_CONTAINS_KEY_ENV")
                val g = System.getenv().getOrDefault("SYSTEM_GETENV_MAP_ENV", "0")
                val h = System.getenv()["SYSTEM_GETENV_INDEX_ENV"]
                val i = env[Holder.QUALIFIED_CONST_KEY]
                val j = env?.get(NULLABLE_TYPED_KEY)
            }
        """.trimIndent()

        val expected = setOf(
            "TYPED_CONST_ENV",
            "TYPED_GET_OR_DEFAULT_ENV",
            "NULLABLE_TYPED_CONST_ENV",
            "DIRECT_GET_OR_DEFAULT_ENV",
            "DIRECT_GET_OR_ELSE_ENV",
            "DIRECT_GET_VALUE_ENV",
            "DIRECT_CONTAINS_KEY_ENV",
            "SYSTEM_GETENV_MAP_ENV",
            "SYSTEM_GETENV_INDEX_ENV",
            "QUALIFIED_CONST_ENV",
        )

        assertEquals(expected, extractEnvKeysFromSourceText(sampleSource))
    }

    @Test
    fun `izin listesinde olu veya celiskili anahtar yok ve gerekceler dolu`() {
        val inBoth = (DELIBERATELY_OMITTED_FROM_ENV_JSON.keys intersect deployEnvJsonKeys).sorted()
        assertEquals(
            "Şu anahtarlar hem `env.json` içinde hem 'bilerek dışarıda' listesinde: $inBoth. " +
                "İzin listesinden silinmeli.",
            emptyList<String>(),
            inBoth,
        )

        val stale = (DELIBERATELY_OMITTED_FROM_ENV_JSON.keys - backendEnvKeys).sorted()
        assertEquals(
            "İzin listesinde olup backend kaynaklarında artık hiç okunmayan anahtarlar var: $stale. " +
                "Ölü satır silinmeli.",
            emptyList<String>(),
            stale,
        )

        val blankReasons = DELIBERATELY_OMITTED_FROM_ENV_JSON.filterValues { it.isBlank() }.keys.sorted()
        assertEquals(
            "İzin listesindeki her anahtarın açık bir gerekçesi olmalı: $blankReasons",
            emptyList<String>(),
            blankReasons,
        )
    }

    @Test
    fun `env_json icinde karsiligi olmayan anahtar yok ve bes degisken mevcut`() {
        val missingFive = (REQUIRED_FIVE_KEYS - deployEnvJsonKeys).sorted()
        assertEquals(
            "Issue #231'deki beş değişkenden `env.json` içinde eksik olanlar: $missingFive",
            emptyList<String>(),
            missingFive,
        )

        val unknownInDeploy = (deployEnvJsonKeys - backendEnvKeys - FORWARD_DECLARED_IN_ENV_JSON.keys).sorted()
        assertEquals(
            "`env.json` içinde tanımlı ama backend kaynaklarında hiç okunmayan anahtarlar var: $unknownInDeploy",
            emptyList<String>(),
            unknownInDeploy,
        )
    }

    /**
     * GitHub Actions'ta `${{ cond && X_PROD || X_STAGING }}` gerçek bir üçlü
     * operatör değildir: `X_PROD` boş/tanımsızsa production'a sessizce
     * `X_STAGING` değerini geçirir ve fail-closed kapılarını atlatır. Bu desen
     * workflow dosyasına geri dönemez. Yalnız deseni örnekleyen YAML
     * açıklama yorumları taranmaz.
     */
    @Test
    fun `workflow icinde production degerini staginge dusuren and-or ifadesi yok`() {
        val offending = findForbiddenFallbackExpressions(workflow)
        assertEquals(
            "`backend-deploy.yml` içinde yasaklı `\${{ ... && ... || ... }}` ifadesi bulundu: $offending. " +
                "Ortama özgü değerler `_PROD` / `_STAGING` olarak ayrı geçirip betikte seçilmelidir.",
            emptyList<String>(),
            offending,
        )

        val syntheticRegression = """
            env:
              ACCOUNT_ID_SALT: >-
                ${'$'}{{ steps.env.outputs.environment == 'production'
                    && secrets.ACCOUNT_ID_SALT_PROD
                    || secrets.ACCOUNT_ID_SALT_STAGING }}
              LLM_DAILY_REQUEST_LIMIT: ${'$'}{{ steps.env.outputs.environment == 'production' && vars.LLM_DAILY_REQUEST_LIMIT_PROD || vars.LLM_DAILY_REQUEST_LIMIT_STAGING }}
        """.trimIndent()
        assertEquals(
            "Yasaklı `&& ... ||` deseni mutasyonda yakalanmalıydı",
            2,
            findForbiddenFallbackExpressions(syntheticRegression).size,
        )

        // Yalnız açıklama yorumunda anılan desen ihlal sayılmamalı; aynı metindeki
        // gerçek bir ifade satırı ise hâlâ yakalanmalı.
        val commentVersusExpression = """
            env:
              # Örnek: ${'$'}{{ cond && X_PROD || X_STAGING }} deseni yasaktır.
              # ACCOUNT_ID_SALT: ${'$'}{{ steps.env.outputs.environment == 'production' && secrets.A || secrets.B }}
              LLM_DAILY_REQUEST_LIMIT: ${'$'}{{ steps.env.outputs.environment == 'production' && vars.LLM_DAILY_REQUEST_LIMIT_PROD || vars.LLM_DAILY_REQUEST_LIMIT_STAGING }}
        """.trimIndent()
        assertEquals(
            "Yorum satırındaki desen yakalanmamalı, gerçek ifade satırı yakalanmalıydı",
            listOf(
                "\${{ steps.env.outputs.environment == 'production' && " +
                    "vars.LLM_DAILY_REQUEST_LIMIT_PROD || vars.LLM_DAILY_REQUEST_LIMIT_STAGING }}",
            ),
            findForbiddenFallbackExpressions(commentVersusExpression),
        )
    }

    /**
     * Adımın `env:` bloğundaki sağ-taraf `secrets.*` / `vars.*` eşlemelerini,
     * `_PROD`/`_STAGING` ayrımını, her `env.json` anahtarının kendi adlı
     * değişkene bağlandığını ve production'da boş `*_PROD` değerinin asla
     * `*_STAGING`'e düşmediğini doğrular.
     */
    @Test
    fun `env_json betigindeki her degisken dogru secrets veya vars kaynagina bagli ve production staginge dusmez`() {
        val stepBindings = parseStepEnvBindings(cloudRunDeployStep)

        assertEquals(
            "DEPLOY_ENV adım çıktısına bağlı olmalıdır",
            "\${{ steps.env.outputs.environment }}",
            stepBindings["DEPLOY_ENV"],
        )

        val directAssignments = ENV_JSON_DIRECT_OS_ENV_ASSIGN_PATTERN.findAll(envJsonDictBody)
            .associate { it.groupValues[1] to it.groupValues[2] }
        SHARED_SECRET_KEYS.forEach { key ->
            assertEquals(
                "Ortak sır '$key' doğrudan secrets.$key kaynağına bağlanmalıdır",
                "\${{ secrets.$key }}",
                stepBindings[key],
            )
            assertEquals(
                "env.json içindeki '$key' anahtarı kendi adlı ortam değişkeninden okunmalıdır",
                key,
                directAssignments[key],
            )
        }

        val pickEnvAssignments = ENV_JSON_PICK_ENV_ASSIGN_PATTERN.findAll(envJsonDictBody)
            .associate { it.groupValues[1] to it.groupValues[2] }

        PER_ENV_SECRET_KEYS.forEach { key ->
            assertFalse(
                "'$key' adım env bloğunda çıplak adla değil _PROD/_STAGING çifti olarak geçirilmelidir",
                key in stepBindings,
            )
            assertEquals(
                "'${key}_PROD' sağ tarafta secrets.${key}_PROD kaynağına bağlanmalıdır",
                "\${{ secrets.${key}_PROD }}",
                stepBindings["${key}_PROD"],
            )
            assertEquals(
                "'${key}_STAGING' sağ tarafta secrets.${key}_STAGING kaynağına bağlanmalıdır",
                "\${{ secrets.${key}_STAGING }}",
                stepBindings["${key}_STAGING"],
            )
            assertEquals(
                "env.json içindeki '$key' anahtarı pick_env(\"$key\") ile kendi adına bağlanmalıdır",
                key,
                pickEnvAssignments[key],
            )
        }

        PER_ENV_VAR_KEYS.forEach { key ->
            assertFalse(
                "'$key' adım env bloğunda çıplak adla değil _PROD/_STAGING çifti olarak geçirilmelidir",
                key in stepBindings,
            )
            assertEquals(
                "'${key}_PROD' sağ tarafta vars.${key}_PROD kaynağına bağlanmalıdır",
                "\${{ vars.${key}_PROD }}",
                stepBindings["${key}_PROD"],
            )
            assertEquals(
                "'${key}_STAGING' sağ tarafta vars.${key}_STAGING kaynağına bağlanmalıdır",
                "\${{ vars.${key}_STAGING }}",
                stepBindings["${key}_STAGING"],
            )
            assertEquals(
                "env.json içindeki '$key' anahtarı pick_env(\"$key\") ile kendi adına bağlanmalıdır",
                key,
                pickEnvAssignments[key],
            )
        }

        // Python betiğinin doğrudan okuduğu tüm os.environ.get(...) anahtarları env bloğunda tanımlı olmalı.
        val pythonDirectReadKeys = PYTHON_OS_ENVIRON_GET_PATTERN.findAll(envJsonPythonScript)
            .map { it.groupValues[1] }
            .toSet()
        val unwiredDirect = (pythonDirectReadKeys - stepBindings.keys).sorted()
        assertEquals(
            "Python betiğinde os.environ.get(...) ile okunan ama adım env bloğunda olmayan anahtarlar: $unwiredDirect",
            emptyList<String>(),
            unwiredDirect,
        )

        // Tüm pick_env(...) çağrıları bilinen _PROD/_STAGING çiftlerinden olmalı.
        val allPickEnvCalls = PYTHON_PICK_ENV_CALL_PATTERN.findAll(envJsonDictBody)
            .map { it.groupValues[1] }
            .toSet()
        val expectedPerEnvKeys = PER_ENV_SECRET_KEYS + PER_ENV_VAR_KEYS
        assertEquals(
            "pick_env(...) çağrıları beklenen ortama özgü çiftlerle birebir eşleşmelidir",
            expectedPerEnvKeys,
            allPickEnvCalls,
        )

        // Python seçim mantığını ayrıştır ve production'da boş _PROD'un asla _STAGING'e düşmediğini doğrula.
        val selector = parsePythonEnvSelector(envJsonPythonScript)
        assertEquals(
            "Production'da *_PROD boşsa değer boş kalmalı, asla *_STAGING'e düşmemeli",
            "",
            selector.pick(
                deployEnv = "production",
                baseName = "ACCOUNT_ID_SALT",
                env = mapOf("ACCOUNT_ID_SALT_PROD" to "", "ACCOUNT_ID_SALT_STAGING" to "staging-tuz"),
            ),
        )
        assertEquals(
            "Production'da *_PROD tanımlı değilse değer boş kalmalı, asla *_STAGING'e düşmemeli",
            "",
            selector.pick(
                deployEnv = "production",
                baseName = "LLM_DAILY_REQUEST_LIMIT",
                env = mapOf("LLM_DAILY_REQUEST_LIMIT_STAGING" to "100"),
            ),
        )
        assertEquals(
            "Production'da *_PROD doluysa kendi değerini seçmeli",
            "500",
            selector.pick(
                deployEnv = "production",
                baseName = "LLM_DAILY_REQUEST_LIMIT",
                env = mapOf("LLM_DAILY_REQUEST_LIMIT_PROD" to "500", "LLM_DAILY_REQUEST_LIMIT_STAGING" to "100"),
            ),
        )
        assertEquals(
            "Staging'de *_STAGING boşsa değer boş kalmalı, asla *_PROD'a düşmemeli",
            "",
            selector.pick(
                deployEnv = "staging",
                baseName = "LLM_DAILY_REQUEST_LIMIT",
                env = mapOf("LLM_DAILY_REQUEST_LIMIT_PROD" to "500", "LLM_DAILY_REQUEST_LIMIT_STAGING" to ""),
            ),
        )
        assertEquals(
            "Staging'de *_STAGING doluysa kendi değerini seçmeli",
            "100",
            selector.pick(
                deployEnv = "staging",
                baseName = "LLM_DAILY_REQUEST_LIMIT",
                env = mapOf("LLM_DAILY_REQUEST_LIMIT_PROD" to "500", "LLM_DAILY_REQUEST_LIMIT_STAGING" to "100"),
            ),
        )
    }

    /**
     * Kabul ölçütü: `ANDROID_PACKAGE_NAME` staging dağıtımında
     * `com.fridgewizard.app.staging`, production dağıtımında
     * `com.fridgewizard.app` olarak üretilmelidir (issue #231).
     */
    @Test
    fun `ANDROID_PACKAGE_NAME ortama gore staging ve production paket adini uretir`() {
        val selector = parsePythonEnvSelector(envJsonPythonScript)
        val line = envJsonDictBody.lines()
            .firstOrNull { it.contains("\"ANDROID_PACKAGE_NAME\"") }
            ?.trim()
            .orEmpty()

        assertTrue("env.json içinde ANDROID_PACKAGE_NAME satırı bulunamadı", line.isNotEmpty())
        assertEquals("com.fridgewizard.app", evaluatePackageName(line, selector, deployEnv = "production"))
        assertEquals("com.fridgewizard.app.staging", evaluatePackageName(line, selector, deployEnv = "staging"))
    }

    /**
     * `verify` ön kontrolü production'da `vars.LLM_DAILY_REQUEST_LIMIT_PROD`
     * yokluğunu imaj gönderilmeden önce `::error::` ile durdurmalıdır.
     */
    @Test
    fun `verify on kontrolu productionda LLM_DAILY_REQUEST_LIMIT_PROD eksigini yakalar`() {
        val verifySecretsStep = extractVerifySecretsStep(workflow)
        val bindings = parseStepEnvBindings(verifySecretsStep)

        assertEquals(
            "verify ön kontrolü vars.LLM_DAILY_REQUEST_LIMIT_PROD değişkenini okumalıdır",
            "\${{ vars.LLM_DAILY_REQUEST_LIMIT_PROD }}",
            bindings["LLM_DAILY_REQUEST_LIMIT_PROD"],
        )

        val runSection = verifySecretsStep.substringAfter("run: |")
        assertTrue(
            "verify ön kontrolü production'da LLM_DAILY_REQUEST_LIMIT_PROD eksikliğini ::error:: ile yakalamalıdır",
            runSection.contains("LLM_DAILY_REQUEST_LIMIT_PROD") &&
                runSection.contains("::error::Production günlük LLM tavanı eksik"),
        )
    }

    /**
     * Issue #237 smoke test adımları:
     * - Korumasız istek testi her `curl` çağrısında `X-App-Version: 2147483647`
     *   gönderir; `DISABLED_FEATURES` içinde olmayan ilk korumalı uca
     *   (`recipes_generate`, `recipes_import`, `ingredients_recognize`, `reports`)
     *   401/403 kimlik doğrulama denetimi yapar, dördü de kapalıysa
     *   `/api/v1/auth/token` ucunu geçersiz belirteçle (401/403) sınar ve
     *   kapalı uçlar için ayrıca 503 `FEATURE_DISABLED` doğrular.
     * - Zorunlu güncelleme kapısı testi `MIN_SUPPORTED_VERSION_CODE` doluysa başlıksız
     *   `POST /api/v1/auth/token` için 426 `UPGRADE_REQUIRED` ve `/health` için 200 bekler;
     *   boşsa sessizce değil `echo` ile atlar.
     * - Her iki adımda da ortama özgü `vars.*_PROD` / `vars.*_STAGING` ayrı bağlanır ve
     *   production'da boş `*_PROD` asla `*_STAGING` değerine düşmez.
     */
    @Test
    fun `smoke test adimlari dogru vars kaynaklarina bagli ve production staginge dusmez`() {
        val bashFallbacks = findForbiddenBashFallbackExpressions(workflow)
        assertEquals(
            "Workflow içinde production değerini staging'e düşüren bash fallback bulundu: $bashFallbacks",
            emptyList<String>(),
            bashFallbacks,
        )

        val syntheticBashFallback = """
            ACTIVE_DISABLED_FEATURES="${'$'}{DISABLED_FEATURES_PROD:-${'$'}DISABLED_FEATURES_STAGING}"
            ACTIVE_MIN_VERSION="${'$'}{MIN_SUPPORTED_VERSION_CODE_PROD:-${'$'}{MIN_SUPPORTED_VERSION_CODE_STAGING}}"
        """.trimIndent()
        assertEquals(
            "Yasaklı bash PROD->STAGING fallback desenleri mutasyonda yakalanmalıydı",
            2,
            findForbiddenBashFallbackExpressions(syntheticBashFallback).size,
        )

        // 1) Smoke test — korumasız istek reddediliyor
        val smokeAuthStep = extractNamedStep(workflow, SMOKE_AUTH_STEP_ANCHOR)
        val authBindings = parseStepEnvBindings(smokeAuthStep)
        assertEquals(
            "Smoke auth adımı DEPLOY_ENV çıktısına bağlı olmalıdır",
            "\${{ steps.env.outputs.environment }}",
            authBindings["DEPLOY_ENV"],
        )
        assertFalse(
            "DISABLED_FEATURES adım env bloğunda çıplak adla değil _PROD/_STAGING çifti olarak geçirilmelidir",
            "DISABLED_FEATURES" in authBindings,
        )
        assertEquals("\${{ vars.DISABLED_FEATURES_PROD }}", authBindings["DISABLED_FEATURES_PROD"])
        assertEquals("\${{ vars.DISABLED_FEATURES_STAGING }}", authBindings["DISABLED_FEATURES_STAGING"])

        val authRun = smokeAuthStep.substringAfter("run: |")
        val disabledSelector = parseBashEnvSelector(authRun, "DISABLED_FEATURES")
        assertEquals(
            "Production'da DISABLED_FEATURES_PROD boşsa asla staging değerine düşmemeli",
            "",
            disabledSelector.pick(
                deployEnv = "production",
                baseName = "DISABLED_FEATURES",
                env = mapOf("DISABLED_FEATURES_PROD" to "", "DISABLED_FEATURES_STAGING" to "recipes_generate"),
            ),
        )
        assertEquals(
            "Production'da DISABLED_FEATURES_PROD doluysa kendi değerini seçmeli",
            "recipes_generate",
            disabledSelector.pick(
                deployEnv = "production",
                baseName = "DISABLED_FEATURES",
                env = mapOf("DISABLED_FEATURES_PROD" to "recipes_generate", "DISABLED_FEATURES_STAGING" to ""),
            ),
        )
        assertEquals(
            "Staging'de DISABLED_FEATURES_STAGING boşsa asla production değerine düşmemeli",
            "",
            disabledSelector.pick(
                deployEnv = "staging",
                baseName = "DISABLED_FEATURES",
                env = mapOf("DISABLED_FEATURES_PROD" to "recipes_generate", "DISABLED_FEATURES_STAGING" to ""),
            ),
        )
        assertEquals(
            "DISABLED_FEATURES_PROD yalnız PROD/STAGING seçim bloğunda kullanılmalıdır",
            1,
            Regex("""\bDISABLED_FEATURES_PROD\b""").findAll(authRun).count(),
        )
        assertEquals(
            "DISABLED_FEATURES_STAGING yalnız PROD/STAGING seçim bloğunda kullanılmalıdır",
            1,
            Regex("""\bDISABLED_FEATURES_STAGING\b""").findAll(authRun).count(),
        )
        val expectedFeatureOrder = listOf(
            "recipes_generate",
            "recipes_import",
            "ingredients_recognize",
            "reports",
        )
        assertEquals(
            "Feature enum sırası smoke test sırasıyla eşleşmelidir",
            expectedFeatureOrder,
            Feature.entries.map { it.wireName },
        )
        val authCandidateLoop = Regex("""for\s+candidate\s+in\s+([^;]+);""").find(authRun)
        assertTrue(
            "Smoke auth adımı kapalı olmayan ilk korumalı ucu sırayla seçmelidir",
            authCandidateLoop != null,
        )
        assertEquals(
            "Kimlik doğrulama aday uç sırası sözleşmeye uymalıdır",
            expectedFeatureOrder,
            authCandidateLoop!!.groupValues[1].trim().split(Regex("""\s+""")),
        )
        val killSwitchLoop = Regex("""for\s+feature\s+in\s+([^;]+);""").find(authRun)
        assertTrue(
            "Smoke auth adımı kapalı uçlar için ayrı kill switch doğrulama döngüsü içermelidir",
            killSwitchLoop != null,
        )
        assertEquals(
            "Kill switch doğrulama döngüsü tüm korumalı özellikleri kapsamalıdır",
            expectedFeatureOrder,
            killSwitchLoop!!.groupValues[1].trim().split(Regex("""\s+""")),
        )
        Feature.entries.forEach { feature ->
            assertTrue(
                "Smoke auth adımı '${feature.wireName}' için '${feature.routePath}' yolunu eşlemelidir",
                authRun.contains(feature.wireName) && authRun.contains(feature.routePath),
            )
        }
        assertTrue(
            "Tüm korumalı özellikler kapalıyken /api/v1/auth/token geçersiz belirteçle sınanmalıdır",
            authRun.contains("/api/v1/auth/token") && authRun.contains("\"integrityToken\""),
        )
        val curlCount = Regex("""\bcurl\s+-sS\b""").findAll(authRun).count()
        val versionHeaderCount = Regex("""-H 'X-App-Version: 2147483647'""").findAll(authRun).count()
        assertEquals(
            "Smoke auth adımında korumalı auth, /api/v1/auth/token yedeği ve kill switch için 3 curl çağrısı olmalıdır",
            3,
            curlCount,
        )
        assertEquals(
            "Smoke auth adımındaki her curl çağrısı X-App-Version: 2147483647 göndermelidir",
            curlCount,
            versionHeaderCount,
        )
        val auth401403Checks = Regex("""\[\s*"\${'$'}STATUS"\s*!=\s*"401"\s*\]\s*&&\s*\[\s*"\${'$'}STATUS"\s*!=\s*"403"\s*\]""")
            .findAll(authRun)
            .count()
        assertEquals(
            "Hem açık korumalı uç hem de /api/v1/auth/token yedeği 401/403 doğrulamalıdır",
            2,
            auth401403Checks,
        )
        assertTrue(
            "Smoke auth adımı kapalı uçlar için ayrıca 503 ve FEATURE_DISABLED doğrulamalıdır",
            authRun.contains("\"\$STATUS\" != \"503\"") && authRun.contains("'\"FEATURE_DISABLED\"'"),
        )

        // 2) Smoke test — zorunlu güncelleme kapısı
        val smokeVersionStep = extractNamedStep(workflow, SMOKE_VERSION_GATE_STEP_ANCHOR)
        val versionBindings = parseStepEnvBindings(smokeVersionStep)
        assertEquals(
            "Smoke sürüm kapısı adımı DEPLOY_ENV çıktısına bağlı olmalıdır",
            "\${{ steps.env.outputs.environment }}",
            versionBindings["DEPLOY_ENV"],
        )
        assertFalse(
            "MIN_SUPPORTED_VERSION_CODE adım env bloğunda çıplak adla değil _PROD/_STAGING çifti olarak geçirilmelidir",
            "MIN_SUPPORTED_VERSION_CODE" in versionBindings,
        )
        assertEquals("\${{ vars.MIN_SUPPORTED_VERSION_CODE_PROD }}", versionBindings["MIN_SUPPORTED_VERSION_CODE_PROD"])
        assertEquals(
            "\${{ vars.MIN_SUPPORTED_VERSION_CODE_STAGING }}",
            versionBindings["MIN_SUPPORTED_VERSION_CODE_STAGING"],
        )

        val versionRun = smokeVersionStep.substringAfter("run: |")
        val minVersionSelector = parseBashEnvSelector(versionRun, "MIN_SUPPORTED_VERSION_CODE")
        assertEquals(
            "Production'da MIN_SUPPORTED_VERSION_CODE_PROD boşsa asla staging değerine düşmemeli",
            "",
            minVersionSelector.pick(
                deployEnv = "production",
                baseName = "MIN_SUPPORTED_VERSION_CODE",
                env = mapOf("MIN_SUPPORTED_VERSION_CODE_PROD" to "", "MIN_SUPPORTED_VERSION_CODE_STAGING" to "10"),
            ),
        )
        assertEquals(
            "Production'da MIN_SUPPORTED_VERSION_CODE_PROD doluysa kendi değerini seçmeli",
            "15",
            minVersionSelector.pick(
                deployEnv = "production",
                baseName = "MIN_SUPPORTED_VERSION_CODE",
                env = mapOf("MIN_SUPPORTED_VERSION_CODE_PROD" to "15", "MIN_SUPPORTED_VERSION_CODE_STAGING" to "10"),
            ),
        )
        assertEquals(
            "Staging'de MIN_SUPPORTED_VERSION_CODE_STAGING boşsa asla production değerine düşmemeli",
            "",
            minVersionSelector.pick(
                deployEnv = "staging",
                baseName = "MIN_SUPPORTED_VERSION_CODE",
                env = mapOf("MIN_SUPPORTED_VERSION_CODE_PROD" to "15", "MIN_SUPPORTED_VERSION_CODE_STAGING" to ""),
            ),
        )
        assertTrue(
            "Smoke sürüm kapısı adımı /api/v1/auth/token için 426 ve UPGRADE_REQUIRED doğrulamalıdır",
            versionRun.contains("/api/v1/auth/token") &&
                versionRun.contains("426") &&
                versionRun.contains("UPGRADE_REQUIRED"),
        )
        assertTrue(
            "Smoke sürüm kapısı adımı /health için 200 doğrulamalıdır",
            versionRun.contains("/health") && versionRun.contains("200"),
        )
        assertTrue(
            "Smoke sürüm kapısı adımı değişken boşsa sessizce değil echo ile atlamalıdır",
            versionRun.contains("echo \"MIN_SUPPORTED_VERSION_CODE boş") && versionRun.contains("exit 0"),
        )
    }

    private fun evaluatePackageName(line: String, selector: PythonEnvSelector, deployEnv: String): String {
        val match = PACKAGE_NAME_TERNARY_PATTERN.find(line)
        assertTrue(
            "ANDROID_PACKAGE_NAME is_prod bayrağına göre koşullu üretilmeli (bulunan satır: $line)",
            match != null,
        )
        val (whenProd, whenOther) = match!!.destructured
        return if (deployEnv == selector.prodEnvValue) whenProd else whenOther
    }

    internal data class PythonEnvSelector(
        val prodEnvValue: String,
        val prodSuffix: String,
        val stagingSuffix: String,
    ) {
        fun pick(deployEnv: String, baseName: String, env: Map<String, String>): String {
            val suffix = if (deployEnv == prodEnvValue) prodSuffix else stagingSuffix
            return env["${baseName}_$suffix"].orEmpty()
        }
    }

    internal data class BashEnvSelector(
        val prodEnvValue: String,
        val targetVar: String,
        val prodSuffix: String,
        val stagingSuffix: String,
    ) {
        fun pick(deployEnv: String, baseName: String, env: Map<String, String>): String {
            val suffix = if (deployEnv == prodEnvValue) prodSuffix else stagingSuffix
            return env["${baseName}_$suffix"].orEmpty()
        }
    }

    internal companion object {
        const val WORKFLOW_PATH = ".github/workflows/backend-deploy.yml"
        const val BACKEND_MAIN_DIR = "backend/src/main/kotlin"

        const val VERIFY_SECRETS_STEP_ANCHOR = "- name: Dağıtım sırları yapılandırılmış mı"
        const val DEPLOY_JOB_ANCHOR = "\n  deploy:"
        const val DEPLOY_STEP_ANCHOR = "- name: Cloud Run'a dağıt"
        const val CLEANUP_STEP_ANCHOR = "- name: Sırları temizle"
        const val SMOKE_AUTH_STEP_ANCHOR = "- name: Smoke test — korumasız istek reddediliyor"
        const val SMOKE_VERSION_GATE_STEP_ANCHOR = "- name: Smoke test — zorunlu güncelleme kapısı"
        const val PYTHON_HEREDOC_START_ANCHOR = "python3 - <<'PY'"
        const val ENV_DICT_START_ANCHOR = "env = {"
        const val ENV_DICT_END_ANCHOR = "with open(env_path"

        /** Issue #231 ile `env.json`'a eklenen beş yapılandırma anahtarı. */
        val REQUIRED_FIVE_KEYS = setOf(
            "GOOGLE_WEB_CLIENT_ID",
            "ACCOUNT_ID_SALT",
            "ACCOUNT_QUOTA_REQUESTS",
            "LLM_DAILY_REQUEST_LIMIT",
            "LLM_THINKING_BUDGET",
        )

        /** Ortamdan bağımsız ortak sırlar (`secrets.<KEY>`). */
        val SHARED_SECRET_KEYS = setOf(
            "GOOGLE_SERVICE_ACCOUNT_EMAIL",
            "GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY",
        )

        /** Ortama özgü sır çiftleri (`secrets.<KEY>_PROD` / `secrets.<KEY>_STAGING`). */
        val PER_ENV_SECRET_KEYS = setOf(
            "AUTH_TOKEN_SECRET",
            "LLM_API_KEY",
            "QUOTA_REDIS_URL",
            "QUOTA_KEY_SALT",
            "ACCOUNT_ID_SALT",
        )

        /** Ortama özgü variable çiftleri (`vars.<KEY>_PROD` / `vars.<KEY>_STAGING`). */
        val PER_ENV_VAR_KEYS = setOf(
            "GOOGLE_WEB_CLIENT_ID",
            "ACCOUNT_QUOTA_REQUESTS",
            "LLM_DAILY_REQUEST_LIMIT",
            "LLM_THINKING_BUDGET",
            "MIN_SUPPORTED_VERSION_CODE",
            "DISABLED_FEATURES",
        )

        /**
         * Backend kaynaklarında okunan ancak `backend-deploy.yml` içindeki
         * `env.json` dosyasında **bilinçli olarak** yer almayan ortam
         * değişkenleri ve gerekçeleri.
         */
        val DELIBERATELY_OMITTED_FROM_ENV_JSON: Map<String, String> = mapOf(
            "PORT" to
                "Cloud Run konteynere PORT değişkenini otomatik enjekte eder ve " +
                    "--env-vars-file içinde PORT verilmesini reddeder (ADR-0006 Karar 5, ADR-0009).",
            "FRIDGE_WIZARD_API_KEY" to
                "Yalnız AUTH_MODE=shared-key (yerel geliştirme ve kontrat testleri) için geçerlidir; " +
                    "dağıtımda AUTH_MODE=integrity-token sabittir (ADR-0008 Karar 1).",
            "GEMINI_API_KEY" to
                "LLM_API_KEY için yerel geliştirme/sağlayıcı yedek adıdır; dağıtımda kanonik LLM_API_KEY kullanılır.",
            "REDIS_URL" to
                "QUOTA_REDIS_URL için sağlayıcı yedek adıdır; dağıtımda kanonik QUOTA_REDIS_URL kullanılır (issue #82).",
            "ACCOUNT_QUOTA_WINDOW_SECONDS" to
                "Uzun pencereli hesap kotası penceresi; dağıtımda kod içi varsayılan (86400 sn = 24 sa) kullanılır, " +
                    "yalnız yerel/test senaryolarında pencereyi daraltmak için okunur (issue #146, ADR-0022).",
            "QUOTA_KEY_PREFIX" to
                "Paylaşılan sayaç anahtar öneki; staging ve production ayrı ortam olduğu için kod içi " +
                    "varsayılan ('fw:quota:') geçerlidir (docs/backend-quota.md).",
            "INTEGRITY_NONCE_REQUIRED" to
                "İstemci nonce gönderen sürüme geçiş tamamlanana dek kod içi güvenli varsayılan (false) " +
                    "tutulur (denetim bulgusu K6, docs/backend-secrets.md).",
            "LLM_MODEL" to
                "Tarif üretim modeli; dağıtımda LlmRecipeGenerator.DEFAULT_MODEL sabiti kullanılır, " +
                    "yalnız yerel/canlı değerlendirme koşularında model ezmek için okunur (issue #11).",
            "GEMINI_MODEL" to
                "LLM_MODEL için yedek ad; dağıtımda LlmRecipeGenerator.DEFAULT_MODEL sabiti kullanılır.",
            "RECOGNITION_MODEL" to
                "Görsel tanıma modeli; dağıtımda LlmIngredientRecognizer.DEFAULT_MODEL sabiti kullanılır (issue #3).",
            "LLM_PRICE_INPUT_PER_MTOK" to
                "Tahmini maliyet loglaması girdi token fiyatı; kod içi varsayılan (DEFAULT_INPUT_PRICE) " +
                    "kullanılır (docs/backend-monitoring.md).",
            "LLM_PRICE_OUTPUT_PER_MTOK" to
                "Tahmini maliyet loglaması çıktı token fiyatı; kod içi varsayılan (DEFAULT_OUTPUT_PRICE) " +
                    "kullanılır (docs/backend-monitoring.md).",
        )

        /**
         * `env.json`'a bu issue (#231) kapsamında eklenen ve okuyucu sınıfı
         * (`llm/LlmThinkingBudget.kt`, issue #11) paralel dalda/PR'da bulunan
         * anahtarlar. Kaynak dosya birleştiğinde doğrudan `backendEnvKeys`
         * kümesine girer.
         */
        val FORWARD_DECLARED_IN_ENV_JSON: Map<String, String> = mapOf(
            "LLM_THINKING_BUDGET" to
                "Düşünme bütçesi yapılandırması (llm/LlmThinkingBudget.kt, issue #11 / #231); " +
                    "dağıtım her merge'de değişkeni silmesin diye env.json'da şimdiden tanımlıdır.",
        )

        fun findMissingFromEnvJson(
            backendKeys: Set<String>,
            envJsonKeys: Set<String>,
            allowedOmissions: Set<String>,
        ): List<String> = (backendKeys - envJsonKeys - allowedOmissions).sorted()

        fun extractVerifySecretsStep(workflowText: String): String {
            val start = workflowText.indexOf(VERIFY_SECRETS_STEP_ANCHOR)
            assertTrue("'$VERIFY_SECRETS_STEP_ANCHOR' çapası bulunamadı.", start >= 0)
            val end = workflowText.indexOf(DEPLOY_JOB_ANCHOR, start)
            assertTrue("'$DEPLOY_JOB_ANCHOR' çapası '$VERIFY_SECRETS_STEP_ANCHOR' sonrasında bulunamadı.", end > start)
            return workflowText.substring(start, end)
        }

        fun extractCloudRunDeployStep(workflowText: String): String {
            val start = workflowText.indexOf(DEPLOY_STEP_ANCHOR)
            assertTrue(
                "'$DEPLOY_STEP_ANCHOR' çapası bulunamadı. Adım adı değiştiyse bu kapı " +
                    "yanlış bölümü tarar ve sessizce yeşil kalır.",
                start >= 0,
            )
            val end = workflowText.indexOf(CLEANUP_STEP_ANCHOR, start)
            assertTrue("'$CLEANUP_STEP_ANCHOR' çapası '$DEPLOY_STEP_ANCHOR' sonrasında bulunamadı.", end > start)
            return workflowText.substring(start, end)
        }

        fun extractNamedStep(workflowText: String, stepAnchor: String): String {
            val start = workflowText.indexOf(stepAnchor)
            assertTrue(
                "'$stepAnchor' çapası bulunamadı. Adım adı değiştiyse bu kapı " +
                    "yanlış bölümü tarar ve sessizce yeşil kalır.",
                start >= 0,
            )
            val nextStep = workflowText.indexOf("\n      - name: ", start + stepAnchor.length)
            return if (nextStep >= 0) workflowText.substring(start, nextStep) else workflowText.substring(start)
        }

        fun extractEnvJsonPythonScript(deployStepText: String): String {
            val start = deployStepText.indexOf(PYTHON_HEREDOC_START_ANCHOR)
            assertTrue("'$PYTHON_HEREDOC_START_ANCHOR' çapası bulunamadı.", start >= 0)
            val end = deployStepText.indexOf(ENV_DICT_END_ANCHOR, start)
            assertTrue("'$ENV_DICT_END_ANCHOR' çapası bulunamadı.", end > start)
            return deployStepText.substring(start, end)
        }

        fun extractEnvJsonDictBody(deployStepText: String): String {
            val start = deployStepText.indexOf(ENV_DICT_START_ANCHOR)
            assertTrue(
                "'$ENV_DICT_START_ANCHOR' çapası bulunamadı. `env.json` üretim biçimi " +
                    "değiştiyse bu kapı güncellenmeli.",
                start >= 0,
            )
            val end = deployStepText.indexOf(ENV_DICT_END_ANCHOR, start)
            assertTrue("'$ENV_DICT_END_ANCHOR' çapası bulunamadı.", end > start)
            return deployStepText.substring(start, end)
        }

        fun parseEnvJsonKeys(workflowText: String): Set<String> =
            ENV_JSON_KEY_PATTERN.findAll(extractEnvJsonDictBody(extractCloudRunDeployStep(workflowText)))
                .map { it.groupValues[1] }
                .toSet()

        fun removeEnvJsonKeyLine(workflowText: String, key: String): String {
            val pattern = Regex("""(?m)^\s+"${Regex.escape(key)}"\s*:.*\n?""")
            val updated = pattern.replace(workflowText, "")
            assertTrue("Mutasyon için workflow içinde '\"$key\":' satırı bulunamadı.", updated != workflowText)
            return updated
        }

        fun parseStepEnvBindings(stepText: String): Map<String, String> {
            val envHeader = stepText.substringBefore("run: |")
            val envStart = envHeader.indexOf("\n        env:\n")
            assertTrue("Adım içinde `env:` bloğu bulunamadı.", envStart >= 0)
            val envBlock = envHeader.substring(envStart + "\n        env:\n".length)

            val bindings = linkedMapOf<String, StringBuilder>()
            var currentKey: String? = null
            envBlock.lines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
                val entryMatch = STEP_ENV_ENTRY_PATTERN.matchEntire(line)
                if (entryMatch != null) {
                    currentKey = entryMatch.groupValues[1]
                    val initial = entryMatch.groupValues[2].trim().removePrefix(">-").removePrefix(">").trim()
                    bindings[currentKey!!] = StringBuilder(initial)
                } else if (currentKey != null && line.startsWith("            ")) {
                    val buf = bindings.getValue(currentKey!!)
                    if (buf.isNotEmpty()) buf.append(' ')
                    buf.append(trimmed)
                }
            }
            return bindings.mapValues { it.value.toString().trim() }
        }

        /**
         * Yasak `${{ ... && ... || ... }}` desenini arar. YAML yorum satırları
         * (`#` ile başlayan, baştaki boşluklar hariç) taranmadan önce atılır:
         * yasak deseni yalnız örnekleyen açıklama yorumu ihlal sayılmamalıdır.
         * Yorumlar çıkarıldıktan sonra satırlar tekrar birleştirilir ki çok
         * satıra yayılan gerçek ifadeler hâlâ yakalanabilsin.
         */
        fun findForbiddenFallbackExpressions(workflowText: String): List<String> {
            val scanned = workflowText.lines()
                .filterNot { it.trimStart().startsWith("#") }
                .joinToString("\n")
            return FORBIDDEN_AND_OR_EXPRESSION_PATTERN.findAll(scanned)
                .map { it.value.replace(Regex("""\s+"""), " ").trim() }
                .toList()
        }

        /**
         * Bash içinde `${X_PROD:-$X_STAGING}` biçiminde production değerini
         * staging'e düşüren fallback ifadelerini arar.
         */
        fun findForbiddenBashFallbackExpressions(workflowText: String): List<String> {
            val scanned = workflowText.lines()
                .filterNot { it.trimStart().startsWith("#") }
                .joinToString("\n")
            return FORBIDDEN_BASH_FALLBACK_PATTERN.findAll(scanned)
                .map { it.value.trim() }
                .toList()
        }

        fun parseBashEnvSelector(runScript: String, baseName: String): BashEnvSelector {
            val escaped = Regex.escape(baseName)
            val pattern = Regex(
                """if\s+\[\s*"\${'$'}DEPLOY_ENV"\s*=\s*"([^"]+)"\s*\]\s*;\s*then\s+""" +
                    """([A-Z][A-Z0-9_]*)="\${'$'}\{${escaped}_(PROD):-\}"\s+""" +
                    """else\s+""" +
                    """\2="\${'$'}\{${escaped}_(STAGING):-\}"\s+""" +
                    """fi""",
            )
            val match = pattern.find(runScript)
            assertTrue(
                "Bash betiğinde '$baseName' için fallback'siz PROD/STAGING seçimi bulunamadı.",
                match != null,
            )
            val (prodEnvValue, targetVar, prodSuffix, stagingSuffix) = match!!.destructured
            assertEquals("production", prodEnvValue)
            assertEquals("PROD", prodSuffix)
            assertEquals("STAGING", stagingSuffix)
            return BashEnvSelector(
                prodEnvValue = prodEnvValue,
                targetVar = targetVar,
                prodSuffix = prodSuffix,
                stagingSuffix = stagingSuffix,
            )
        }

        fun parsePythonEnvSelector(pythonScript: String): PythonEnvSelector {
            val isProdMatch = PYTHON_IS_PROD_PATTERN.find(pythonScript)
            assertTrue(
                "Python betiğinde `is_prod = os.environ.get(\"DEPLOY_ENV\") == \"production\"` tanımı bulunamadı.",
                isProdMatch != null,
            )
            val prodEnvValue = isProdMatch!!.groupValues[1]
            assertEquals("production", prodEnvValue)

            val suffixMatch = PYTHON_ENV_SUFFIX_PATTERN.find(pythonScript)
            assertTrue(
                "Python betiğinde `env_suffix = \"PROD\" if is_prod else \"STAGING\"` tanımı bulunamadı.",
                suffixMatch != null,
            )
            val (prodSuffix, stagingSuffix) = suffixMatch!!.destructured
            assertEquals("PROD", prodSuffix)
            assertEquals("STAGING", stagingSuffix)

            val defStart = pythonScript.indexOf("def pick_env(")
            assertTrue("Python betiğinde `def pick_env(...)` fonksiyonu bulunamadı.", defStart >= 0)
            val defEnd = pythonScript.indexOf("env_path =", defStart)
            assertTrue("`def pick_env` sonrasında `env_path =` bulunamadı.", defEnd > defStart)
            val pickEnvBodyLines = pythonScript.substring(defStart, defEnd)
                .lines()
                .drop(1)
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
            assertEquals(
                "pick_env yalnız tek bir fallback'siz `os.environ.get(f\"{base_name}_{env_suffix}\", \"\")` " +
                    "dönüş satırı içermelidir; bulunan gövde: $pickEnvBodyLines",
                listOf("""return os.environ.get(f"{base_name}_{env_suffix}", "")"""),
                pickEnvBodyLines,
            )

            return PythonEnvSelector(
                prodEnvValue = prodEnvValue,
                prodSuffix = prodSuffix,
                stagingSuffix = stagingSuffix,
            )
        }

        fun extractConstantsFromSourceText(sourceText: String): Map<String, String> {
            val content = stripComments(sourceText.replace("\r\n", "\n"))
            return CONST_STRING_PATTERN.findAll(content)
                .associate { it.groupValues[1] to it.groupValues[2] }
        }

        fun extractEnvKeysFromSourceText(
            sourceText: String,
            externalConstants: Map<String, String> = emptyMap(),
        ): Set<String> {
            val content = stripComments(sourceText.replace("\r\n", "\n"))
            val constants = externalConstants + CONST_STRING_PATTERN.findAll(content)
                .associate { it.groupValues[1] to it.groupValues[2] }

            val direct = DIRECT_ENV_READ_PATTERN.findAll(content)
                .map { it.groupValues[1] }
            val viaConst = CONST_ENV_READ_PATTERN.findAll(content)
                .mapNotNull { constants[it.groupValues[1]] }

            return (direct + viaConst).toSet()
        }

        private fun stripComments(source: String): String =
            source
                .replace(BLOCK_COMMENT_PATTERN, "")
                .replace(LINE_COMMENT_PATTERN, "")

        val ENV_JSON_KEY_PATTERN = Regex("""^\s+"([A-Z][A-Z0-9_]+)"\s*:""", RegexOption.MULTILINE)
        val STEP_ENV_ENTRY_PATTERN = Regex("""^\s{10}([A-Z][A-Z0-9_]+)\s*:\s*(.*)$""")
        val FORBIDDEN_AND_OR_EXPRESSION_PATTERN = Regex("""\$\{\{[^}]*&&[^}]*\|\|[^}]*\}\}""")
        val FORBIDDEN_BASH_FALLBACK_PATTERN = Regex("""\${'$'}\{[A-Z0-9_]+_PROD:-[^}]*STAGING[^}]*\}""")
        val PYTHON_OS_ENVIRON_GET_PATTERN = Regex("""os\.environ\.get\(\s*"([A-Z][A-Z0-9_]+)"""")
        val PYTHON_PICK_ENV_CALL_PATTERN = Regex("""pick_env\(\s*"([A-Z][A-Z0-9_]+)"\s*\)""")
        val ENV_JSON_PICK_ENV_ASSIGN_PATTERN = Regex(
            """^\s+"([A-Z][A-Z0-9_]+)"\s*:\s*pick_env\(\s*"([A-Z][A-Z0-9_]+)"\s*\)\s*,?\s*$""",
            RegexOption.MULTILINE,
        )
        val ENV_JSON_DIRECT_OS_ENV_ASSIGN_PATTERN = Regex(
            """^\s+"([A-Z][A-Z0-9_]+)"\s*:\s*os\.environ\.get\(\s*"([A-Z][A-Z0-9_]+)"\s*,\s*""\s*\)\s*,?\s*$""",
            RegexOption.MULTILINE,
        )
        val PYTHON_IS_PROD_PATTERN = Regex(
            """^\s*is_prod\s*=\s*os\.environ\.get\(\s*"DEPLOY_ENV"\s*\)\s*==\s*"([^"]+)"\s*$""",
            RegexOption.MULTILINE,
        )
        val PYTHON_ENV_SUFFIX_PATTERN = Regex(
            """^\s*env_suffix\s*=\s*"([^"]+)"\s+if\s+is_prod\s+else\s+"([^"]+)"\s*$""",
            RegexOption.MULTILINE,
        )
        val PACKAGE_NAME_TERNARY_PATTERN = Regex(
            """"ANDROID_PACKAGE_NAME"\s*:\s*"([^"]+)"\s+if\s+is_prod\s+else\s+"([^"]+)"""",
        )

        val DIRECT_ENV_READ_PATTERN = Regex(
            """(?:\benv\b|\benvironment\b|System\.getenv(?:\s*\(\s*\))?|\bpresent\b)\s*(?:\[\s*|\(\s*|\??\.\s*(?:get|getValue|getOrDefault|getOrElse|containsKey)\s*\(\s*)"([A-Z][A-Z0-9_]+)"\s*[\]),]""",
        )
        val CONST_ENV_READ_PATTERN = Regex(
            """(?:\benv\b|\benvironment\b|System\.getenv(?:\s*\(\s*\))?|\bpresent\b)\s*(?:\[\s*|\(\s*|\??\.\s*(?:get|getValue|getOrDefault|getOrElse|containsKey)\s*\(\s*)(?:[A-Za-z_][A-Za-z0-9_]*\.)*([A-Z][A-Z0-9_]+)\s*[\]),]""",
        )
        val CONST_STRING_PATTERN = Regex(
            """\bval\s+([A-Z][A-Z0-9_]+)(?:\s*:\s*String\??)?\s*=\s*"([A-Z][A-Z0-9_]+)"""",
        )

        val BLOCK_COMMENT_PATTERN = Regex("""/\*[\s\S]*?\*/""")
        val LINE_COMMENT_PATTERN = Regex("""^\s*//.*$""", RegexOption.MULTILINE)
    }
}
