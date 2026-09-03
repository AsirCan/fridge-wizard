package com.fridgewizard.app.architecture

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Tüm verilerimi sil" akışının gerçekten **tümünü** sildiğini denetler
 * (issue #18, #106).
 *
 * Bu kapı somut bir kazadan doğdu. Issue #18 ("tüm verilerimi sil") kapandıktan
 * sonra kiler eklendi (issue #21). `PantryDao.deleteAll()` yazıldı ve yorumuna
 * *"Tüm verilerimi sil akışı (issue #18)"* düşüldü — ama
 * [com.fridgewizard.app.domain.usecase.ClearAllUserDataUseCase] hiç
 * güncellenmedi. Sonuç: kullanıcı "tüm verilerimi sil" diyor, kiler kalıyor.
 *
 * Sessiz başarısızlık biçimi `CiTestCoverageTest`'inkiyle aynı: yeni bir şey
 * eklenir, kendi testleri yeşildir, **listeye eklenmesi unutulur** ve hiçbir
 * kapı bunu görmez. Fark şu ki buradaki bedel bir test boşluğu değil, Play
 * politikasına göre yerine getirilmemiş bir silme talebidir — kısmi silme
 * silme sayılmaz.
 *
 * Kural: `domain/repository` altında toplu silme sunan her depo, silme
 * akışının kurucusunda anılmalıdır.
 */
class UserDataDeletionCoverageTest {

    private val repoRoot = File("..")

    private val repositoryDir =
        repoRoot.resolve("app/src/main/java/com/fridgewizard/app/domain/repository")

    private val useCaseFile =
        repoRoot.resolve("app/src/main/java/com/fridgewizard/app/domain/usecase/ClearAllUserDataUseCase.kt")

    /** Toplu silme sunan depolar: `clearAll()`, `deleteAll()` ya da `clear()`. */
    private val bulkDeleteRepositories: List<String> by lazy {
        assertTrue("depo dizini bulunamadı: ${repositoryDir.absolutePath}", repositoryDir.isDirectory)

        repositoryDir.listFiles { file -> file.extension == "kt" }
            .orEmpty()
            .filter { file -> BULK_DELETE.containsMatchIn(file.readText()) }
            .map { it.nameWithoutExtension }
            .sorted()
    }

    private val useCaseSource: String by lazy {
        assertTrue("silme akışı bulunamadı: ${useCaseFile.absolutePath}", useCaseFile.isFile)
        useCaseFile.readText()
    }

    @Test
    fun `tarayici bozulmadi`() {
        // Ayrıştırıcı bozulursa aşağıdaki test boş listeyle yeşil kalırdı.
        assertTrue(
            "Toplu silme sunan hiçbir depo bulunamadı; tarama deseni değişmiş olabilir.",
            bulkDeleteRepositories.size >= 4,
        )
        assertTrue(
            "PantryRepository taranan listede olmalı: $bulkDeleteRepositories",
            "PantryRepository" in bulkDeleteRepositories,
        )
    }

    /** Kurucudaki `private val <ad>: <Tip>` eşlemesi. */
    private val constructorProperties: Map<String, String> by lazy {
        CONSTRUCTOR_PROPERTY.findAll(useCaseSource)
            .associate { match -> match.groupValues[2] to match.groupValues[1] }
    }

    @Test
    fun `toplu silme sunan her depo silme akisinda cagriliyor`() {
        // Yalnız "kurucuda anılıyor mu" yetmez: bir depo enjekte edilip
        // çağrılmadan bırakılabilir — ilk denemede bu kapı tam olarak o
        // durumu kaçırdı. Denetlenen şey **çağrının kendisi**.
        val notCleared = bulkDeleteRepositories.filter { type ->
            val property = constructorProperties[type]
                ?: return@filter true // hiç enjekte edilmemiş
            BULK_DELETE_METHODS.none { method -> useCaseSource.contains("$property.$method()") }
        }

        assertTrue(
            "Bu depolar toplu silme sunuyor ama `ClearAllUserDataUseCase` onları silmiyor: " +
                "$notCleared.\n" +
                "Kullanıcı \"tüm verilerimi sil\" dediğinde bu veriler cihazda kalır. Play " +
                "politikası kısmi silmeyi silme saymaz (issue #106); gizlilik politikasında " +
                "istisna olarak yazılı değilse akışa eklenmelidir.",
            notCleared.isEmpty(),
        )
    }

    private companion object {
        /**
         * `suspend` **isteğe bağlı**, bilinçli olarak.
         *
         * Kapının ilk hâli yalnız `suspend fun` arıyordu ve bu bir kör noktaydı:
         * bellek içi bir depo I/O yapmaz, dolayısıyla `clear()`'ı askıya alan
         * fonksiyon olmaz. `RecipeSessionRepository.clear()` tam olarak böyleydi
         * — kullanıcının doğrulanmış malzeme listesini tutuyor, silme akışında
         * çağrılmıyordu ve kapı onu **hiç görmedi** (issue #106, 3 Eylül 2026).
         *
         * Verinin kalıcı olmaması silinmemesini haklı çıkarmaz: kullanıcı "sil"
         * dediği anda o veri hâlâ oradadır.
         */
        val BULK_DELETE = Regex("""(?:suspend )?fun (clearAll|deleteAll|clear)\(\)""")
        val CONSTRUCTOR_PROPERTY = Regex("""private val (\w+): (\w+Repository)""")
        val BULK_DELETE_METHODS = listOf("clearAll", "deleteAll", "clear")
    }
}
