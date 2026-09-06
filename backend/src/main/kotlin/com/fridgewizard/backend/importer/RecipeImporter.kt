package com.fridgewizard.backend.importer

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.utils.io.readAvailable

/**
 * Bir tarif sayfasını indirir ve `schema.org/Recipe` verisini çıkarır
 * (issue #150, ADR-0023).
 *
 * Sırayı bozmamak önemli: **önce** [ImportUrlGuard], sonra indirme. Guard'ın
 * indirmeden sonra çalıştığı bir sıra, korumanın tamamını anlamsız kılardı —
 * istek çoktan gitmiş olurdu.
 */
class RecipeImporter(
    private val httpClient: HttpClient,
    private val guard: ImportUrlGuard = ImportUrlGuard(),
    private val maxBytes: Int = MAX_PAGE_BYTES,
) {

    sealed interface Result {
        data class Imported(val recipe: ParsedRecipe, val sourceUrl: String) : Result

        /** Adres reddedildi: biçimsiz, `https` değil ya da iç ağa işaret ediyor. */
        data object RejectedUrl : Result

        /** Sayfa indirildi ama kullanılabilir tarif verisi yok. */
        data object NoRecipe : Result
    }

    suspend fun import(rawUrl: String): Result {
        val uri = guard.accept(rawUrl) ?: return Result.RejectedUrl

        val html = runCatching { fetch(uri.toString()) }.getOrNull() ?: return Result.NoRecipe
        val parsed = JsonLdRecipeParser.parse(html) ?: return Result.NoRecipe

        // Adımsız/malzemesiz bir "tarif" kullanıcıya boş bir kart göstermek
        // olurdu; desteklenmeyen sayfa sayılıyor (issue #150 kabul ölçütü).
        if (!parsed.isUsable) return Result.NoRecipe

        return Result.Imported(parsed, uri.toString())
    }

    /**
     * Sayfayı **sınırlı** okur.
     *
     * Gövde boyutu sınırı `Content-Length` başlığına güvenmiyor: başlık
     * yalancı olabilir ya da hiç gelmeyebilir (chunked). Okuma parça parça
     * yapılıyor ve sınır aşıldığı anda kesiliyor — sunucunun belleğini
     * karşıdaki sayfanın boyutuna teslim etmemek için.
     */
    private suspend fun fetch(url: String): String {
        val response: HttpResponse = httpClient.get(url) {
            // Bazı siteler tarayıcı olmayan istemcilere HTML yerine boş sayfa
            // döndürüyor; kim olduğumuzu açıkça söylemek hem dürüst hem işe yarar.
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
        }

        // İçerik türü HTML değilse ayrıştıracak bir şey yok; indirmeye devam
        // etmek boşuna bant genişliği.
        val contentType = response.contentType()?.contentSubtype?.lowercase()
        if (contentType != null && contentType !in HTML_SUBTYPES) return ""

        val channel = response.bodyAsChannel()
        val buffer = ByteArray(READ_CHUNK_BYTES)
        val collected = StringBuilder()
        var total = 0

        while (total < maxBytes) {
            val read = channel.readAvailable(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            total += read
            collected.append(String(buffer, 0, read, Charsets.UTF_8))
        }
        return collected.toString()
    }

    companion object {
        /**
         * Okunacak en çok bayt. Tarif sayfaları reklam ve betikle şişiyor ama
         * JSON-LD bloğu `<head>` içinde, yani baş taraf yeterli. Sınır bellek
         * koruması: sınırsız okuma, tek bir istekle sunucuyu düşürmenin en
         * kolay yolu.
         */
        const val MAX_PAGE_BYTES = 2 * 1024 * 1024

        private const val READ_CHUNK_BYTES = 16 * 1024

        private val HTML_SUBTYPES = setOf("html", "xhtml+xml")

        private const val USER_AGENT = "FridgeWizardBot/1.0 (+recipe import; respects robots)"
    }
}
