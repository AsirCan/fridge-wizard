package com.fridgewizard.backend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dağıtım öncesi "eksik sırla açılma" sözleşmesi (denetim bulgusu K6).
 *
 * Geliştirme ortamında eksik yapılandırma bilinçli bir kolaylıktır: servis
 * sahte fikstürlerle açılır ve bu, yerelde doğru davranıştır. Staging/üretimde
 * aynı hoşgörü sessiz bir felakete dönüşür — `/health` `ok` der, dağıtım yeşil
 * görünür ve uygulama kapısı açık ya da sahte veriyle çalışır. Bu yüzden
 * burada test edilen şey özellik değil **açılmama** kararıdır.
 *
 * Ortam haritası enjekte edilir ([ServerConfig.fromEnvironment] parametresi):
 * gerçek `System.getenv()` okunmaz, böylece test koştuğu makinenin
 * değişkenlerinden bağımsızdır.
 */
class DeploymentReadinessTest {

    /**
     * Üretimde bugün zorunlu olan **her** değişkeni taşıyan taban harita.
     *
     * Testler buradan tek tek değişken çıkararak "eksikse açılmaz" kuralını
     * yalıtılmış biçimde doğrular; aksi halde bir değişkeni eksiltmek başka bir
     * kontrolü de tetikler ve testin neyi kanıtladığı belirsizleşirdi.
     */
    private val fullProductionEnv: Map<String, String> = mapOf(
        "APP_ENV" to "production",
        "AUTH_MODE" to "integrity-token",
        "AUTH_TOKEN_SECRET" to "s".repeat(32),
        "ANDROID_PACKAGE_NAME" to "com.fridgewizard.app",
        "GOOGLE_SERVICE_ACCOUNT_EMAIL" to "sa@ornek.test",
        "GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY" to "anahtar",
        "LLM_API_KEY" to "anahtar",
        "LLM_DAILY_REQUEST_LIMIT" to "500",
        "QUOTA_REDIS_URL" to "redis://localhost:6379",
        "QUOTA_KEY_SALT" to "tuz",
    )

    /** Yapılandırma hatasını yakalar; hatanın türü sözleşmenin parçası. */
    private fun failureOf(env: Map<String, String>): IllegalStateException {
        val error = runCatching { ServerConfig.fromEnvironment(env) }.exceptionOrNull()
        assertTrue("yapılandırma hatası beklenir, gelen: $error", error is IllegalStateException)
        return error as IllegalStateException
    }

    // --- mutlu yol ---

    @Test
    fun `tam uretim yapilandirmasi acilir`() {
        val config = ServerConfig.fromEnvironment(fullProductionEnv)

        assertEquals(AppEnv.PRODUCTION, config.appEnv)
        assertEquals(AuthMode.INTEGRITY_TOKEN, config.authMode)
    }

    /**
     * Yerel geliştirme bilinçli olarak hoşgörülü kalır: yalnız paylaşılan
     * anahtar yeterlidir ve hiçbir dağıtım kontrolü koşmaz. Bu test, K6
     * sertleştirmesinin günlük geliştirme akışını kilitlemediğini sabitler.
     */
    @Test
    fun `gelistirme ortami eski gevsek yapilandirmayla acilir`() {
        val config = ServerConfig.fromEnvironment(mapOf("FRIDGE_WIZARD_API_KEY" to "anahtar"))

        assertEquals(AppEnv.DEVELOPMENT, config.appEnv)
    }

    // --- eksik sırda açılmama ---

    /**
     * Üretimde sırları elle giren biri, her denemede **yalnız bir** eksiği
     * öğrenseydi dağıtım döngüsü uzardı; bu yüzden her zorunlu değişkenin
     * yokluğu tek başına servisi kapatmalı ve adı mesajda geçmelidir.
     */
    @Test
    fun `uretimde zorunlu degiskenlerin eksikligi servisi acmaz`() {
        val required = listOf(
            "GOOGLE_SERVICE_ACCOUNT_EMAIL",
            "GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY",
            "LLM_API_KEY",
            "QUOTA_REDIS_URL",
            "LLM_DAILY_REQUEST_LIMIT",
        )

        required.forEach { name ->
            // Redis adresi yoksa tuz da anlamsızdır; ikisi birlikte kaldırılır.
            val env = if (name == "QUOTA_REDIS_URL") {
                fullProductionEnv - name - "QUOTA_KEY_SALT"
            } else {
                fullProductionEnv - name
            }

            val error = failureOf(env)
            assertTrue(
                "'$name' eksikken hata mesajı değişkeni adlandırmalı: ${error.message}",
                error.message?.contains(name) == true,
            )
        }
    }

    /** Sağlayıcılar anahtarı kendi adlarıyla (`GEMINI_API_KEY`) enjekte eder. */
    @Test
    fun `gemini anahtari llm anahtari yerine gecer`() {
        val config = ServerConfig.fromEnvironment(
            fullProductionEnv - "LLM_API_KEY" + ("GEMINI_API_KEY" to "anahtar"),
        )

        assertEquals(AppEnv.PRODUCTION, config.appEnv)
    }

    /**
     * Staging tek örnekle koşabilir; paylaşılan sayaç orada zorunlu değildir.
     * Zorunlu kılmak, provayı üretim altyapısı kurmadan imkânsız hale
     * getirirdi (ADR-0018). Üretimde ise kota örnek sayısıyla çarpılamaz.
     */
    @Test
    fun `staging paylasilan sayac istemez`() {
        val config = ServerConfig.fromEnvironment(
            fullProductionEnv - "QUOTA_REDIS_URL" - "QUOTA_KEY_SALT" + ("APP_ENV" to "staging"),
        )

        assertEquals(AppEnv.STAGING, config.appEnv)
        assertNull(config.quotaRedisUri)
    }

    /**
     * Paylaşılan anahtar modu üretimde kabul edilmez (ADR-0008): anahtar
     * sızarsa cihaz bütünlüğü hiç sorulmaz. Hata, düzeltmeyi göstermeli —
     * bu yüzden mesaj beklenen modu adıyla söyler.
     */
    @Test
    fun `uretimde paylasilan anahtar modu reddedilir`() {
        val error = failureOf(
            fullProductionEnv + mapOf(
                "AUTH_MODE" to "shared-key",
                "FRIDGE_WIZARD_API_KEY" to "anahtar",
            ),
        )

        assertTrue(
            "hata mesajı beklenen modu adlandırmalı: ${error.message}",
            error.message?.contains("AUTH_MODE=integrity-token") == true,
        )
    }

    /** Eksikler tek tek değil **hep birlikte** bildirilir (K6). */
    @Test
    fun `eksik degiskenler birlikte bildirilir`() {
        val error = failureOf(
            fullProductionEnv - "GOOGLE_SERVICE_ACCOUNT_EMAIL" - "GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY",
        )

        assertTrue(
            "servis hesabı e-postası mesajda olmalı: ${error.message}",
            error.message?.contains("GOOGLE_SERVICE_ACCOUNT_EMAIL") == true,
        )
        assertTrue(
            "servis hesabı anahtarı mesajda olmalı: ${error.message}",
            error.message?.contains("GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY") == true,
        )
    }

    /**
     * Yazım hatası sessizce geliştirmeye düşmemeli: `prodd` yazan bir
     * dağıtımda tüm sertleştirme kuralları atlanır ve bunu kimse fark etmezdi.
     * Kısa ad (`prod`) ise bilinçli olarak tanınır — üreticiler onu kullanıyor.
     */
    @Test
    fun `gecersiz APP_ENV acilmaz, kisaltmalar taninir`() {
        val error = runCatching {
            ServerConfig.fromEnvironment(fullProductionEnv + ("APP_ENV" to "prodd"))
        }.exceptionOrNull()

        assertTrue("'prodd' için hata beklenir, gelen: $error", error is IllegalStateException)
        assertEquals(AppEnv.PRODUCTION, AppEnv.parse("prod"))
        assertEquals(AppEnv.DEVELOPMENT, AppEnv.parse(null))
    }

    // --- günlük model tavanı (K6, issue #231) ---

    /**
     * Bütçe alarmı harcamayı durdurmaz (`docs/backend-quota.md:141-143`);
     * tavan durdurur. Bu yüzden `APP_ENV=production`'da `LLM_DAILY_REQUEST_LIMIT`
     * zorunludur (issue #231): tanımsız veya boş (`env.json` varsayılanı `""`)
     * bırakıldığında servis açılmaz. Staging'de ise isteğe bağlı kalır.
     */
    @Test
    fun `uretimde gunluk LLM tavani zorunludur, stagingde istege baglidir`() {
        val missingError = failureOf(fullProductionEnv - "LLM_DAILY_REQUEST_LIMIT")
        assertTrue(
            "Eksik LLM_DAILY_REQUEST_LIMIT mesajda adlandırılmalı: ${missingError.message}",
            missingError.message?.contains("LLM_DAILY_REQUEST_LIMIT") == true,
        )

        val blankError = failureOf(fullProductionEnv + ("LLM_DAILY_REQUEST_LIMIT" to ""))
        assertTrue(
            "Boş LLM_DAILY_REQUEST_LIMIT mesajda adlandırılmalı: ${blankError.message}",
            blankError.message?.contains("LLM_DAILY_REQUEST_LIMIT") == true,
        )

        val stagingConfig = ServerConfig.fromEnvironment(
            fullProductionEnv - "LLM_DAILY_REQUEST_LIMIT" + ("APP_ENV" to "staging"),
        )
        assertEquals(AppEnv.STAGING, stagingConfig.appEnv)
        assertNull(
            "Staging'de tanımsız tavan 'sınır yok' demektir",
            stagingConfig.llmDailyRequestLimit,
        )
    }

    /**
     * Geçersiz bir değer **sessizce** "tavan yok"a düşmemeli: bir yazım
     * hatası, harcamanın sınırlandığı sanılmasına yol açardı — kapalı bir
     * tavanın en pahalı biçimi tam olarak budur.
     */
    @Test
    fun `gunluk LLM tavani okunur ve gecersiz deger servisi acmaz`() {
        assertEquals(
            500,
            ServerConfig.fromEnvironment(fullProductionEnv).llmDailyRequestLimit,
        )

        listOf("0", "-5", "x").forEach { raw ->
            val error = runCatching {
                ServerConfig.fromEnvironment(fullProductionEnv + ("LLM_DAILY_REQUEST_LIMIT" to raw))
            }.exceptionOrNull()

            assertTrue("'$raw' için hata beklenir, gelen: $error", error is IllegalStateException)
        }
    }

    /**
     * `backend-deploy.yml` içindeki `env.json`, tanımlanmamış Actions
     * variable/secret değerlerini boş dize (`""`) olarak yazar. İsteğe bağlı
     * yapılandırmalar boş dize geldiğinde kapalı (`null`) sayılmalı, yarım
     * Google giriş yapılandırması ise açılışı reddetmelidir (issue #231).
     */
    @Test
    fun `env_json bos dizeleri istege bagli alanlarda kapali sayilir, yarim girisi reddeder`() {
        val config = ServerConfig.fromEnvironment(
            fullProductionEnv + mapOf(
                "GOOGLE_WEB_CLIENT_ID" to "",
                "ACCOUNT_ID_SALT" to "",
                "ACCOUNT_QUOTA_REQUESTS" to "",
            ),
        )

        assertNull(config.googleWebClientId)
        assertNull(config.accountIdSalt)
        assertNull(config.accountQuotaRequests)

        val halfConfigured = failureOf(
            fullProductionEnv + mapOf(
                "GOOGLE_WEB_CLIENT_ID" to "istemci.apps.googleusercontent.com",
                "ACCOUNT_ID_SALT" to "",
            ),
        )
        assertTrue(
            "Yarım Google giriş yapılandırması reddedilmeli: ${halfConfigured.message}",
            halfConfigured.message?.contains("ACCOUNT_ID_SALT") == true,
        )
    }
}
