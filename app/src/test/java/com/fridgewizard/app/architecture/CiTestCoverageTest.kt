package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CI'ın gerçekten koştuğu modülleri denetler (issue #35, ADR-0017).
 *
 * `pr-validation.yml` unit test adımında modülleri **tek tek** sayıyor:
 * `test` görevi Android modülünde bütün varyantları koşacağı için toptan
 * çağrılmıyor. Bu, sessiz bir başarısızlık biçimi doğuruyor: yeni bir modül
 * eklenir, testleri yerelde yeşildir, CI o modülü hiç görmez ve pipeline
 * yeşil kalır. CLAUDE.md'nin "yeşil CI doğrulandı demek değildir" uyarısının
 * tam olarak beslendiği durum.
 *
 * Bu test tam da bu değişiklikte bir kez gerçekleşti: `:core:model` ve
 * `:core:common` ayrıldığında 58 test CI listesinin dışında kalmıştı.
 */
class CiTestCoverageTest {

    private companion object {
        /** `:app` Android modülü; unit testleri varyant görevi ile koşulur. */
        const val ANDROID_APP_TASK = ":app:testDebugUnitTest"

        /** Unit test adımının başladığı ve bittiği çapalar. */
        const val STEP_START = "- name: Unit testler"
        const val STEP_END = "- name: Unit test coverage"
    }

    private val repoRoot = File("..")

    private val includedProjects: List<String> by lazy {
        val settings = repoRoot.resolve("settings.gradle.kts")
        assertTrue("settings.gradle.kts bulunamadı: ${settings.absolutePath}", settings.exists())
        Regex("""include\("(:[^"]+)"\)""")
            .findAll(settings.readText())
            .map { it.groupValues[1] }
            .toList()
    }

    private val unitTestStep: String by lazy {
        val workflow = repoRoot.resolve(".github/workflows/pr-validation.yml")
        assertTrue("pr-validation.yml bulunamadı: ${workflow.absolutePath}", workflow.exists())
        val text = workflow.readText()

        // Çapaların **gerçekten bulunduğu** doğrulanır. `substringAfter`
        // ayraç yoksa dizenin tamamını döndürür (`missingDelimiterValue = this`),
        // yani adım adı değiştiğinde kapı sessizce **bütün workflow dosyasını**
        // taramaya başlar. Ölçüldü: adım "Birim testler" olarak yeniden
        // adlandırıldığında kapı yeşil kaldı — kapsamı değişmiş, kendisi bunu
        // hiç söylememişti (3 Eylül 2026).
        //
        // Kapsamı sessizce genişleyen bir kapı, dar olduğunu sandığınız için
        // güvendiğiniz kapıdır.
        listOf(STEP_START, STEP_END).forEach { anchor ->
            assertTrue(
                "pr-validation.yml içinde '$anchor' adımı bulunamadı. Adım adı " +
                    "değiştiyse bu testteki çapa da güncellenmeli; yoksa kapı " +
                    "yanlış bölümü tarar ve sessizce yeşil kalır.",
                text.contains(anchor),
            )
        }

        text.substringAfter(STEP_START).substringBefore(STEP_END)
    }

    @Test
    fun `settings dosyasi bos degil`() {
        // Ayrıştırıcı bozulursa aşağıdaki test boş listeyle yeşil kalırdı.
        assertTrue(
            "settings.gradle.kts'ten hiçbir modül okunamadı; include(\"…\") deseni değişmiş olabilir.",
            includedProjects.size >= 4,
        )
        assertTrue(":app okunamadı: $includedProjects", ":app" in includedProjects)
    }

    @Test
    fun `her modulun testleri CI'da kosuyor`() {
        val missing = includedProjects.filterNot { project ->
            if (project == ":app") {
                unitTestStep.contains(ANDROID_APP_TASK)
            } else {
                unitTestStep.contains("$project:test")
            }
        }

        assertTrue(
            "Bu modüllerin testleri `pr-validation.yml` unit test adımında koşmuyor: $missing.\n" +
                "Testleri yerelde yeşil olsa bile CI onları hiç görmez ve pipeline yeşil kalır — " +
                "yani merge'i bloklayan hiçbir şey yoktur. Adıma `$missing`in `:<modül>:test` " +
                "görevini ekleyin (ADR-0017).",
            missing.isEmpty(),
        )
    }
}
