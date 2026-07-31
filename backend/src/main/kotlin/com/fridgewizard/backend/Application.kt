package com.fridgewizard.backend

import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.recipe.RecipeGenerator
import com.fridgewizard.backend.security.ClientAuthenticator
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import java.time.Duration

/**
 * Servis yapılandırması.
 *
 * ADR-0006 Karar 5: hosting'e özgü SDK yok; her şey ortam değişkeninden okunur
 * ve port `PORT`'tan gelir (Cloud Run, Fly.io ve Railway'in ortak sözleşmesi).
 * Bu sayede dağıtım kararı ucuza ertelenebiliyor.
 */
data class ServerConfig(
    val port: Int,
    val apiKey: String,
    val rateLimitRequests: Int,
    val rateLimitWindow: Duration,
) {
    companion object {
        fun fromEnvironment(env: Map<String, String> = System.getenv()): ServerConfig = ServerConfig(
            port = env["PORT"]?.toIntOrNull() ?: DEFAULT_PORT,
            // Sır kaynak kodda tutulmaz; yokluğunda servis bilinçli olarak açılmaz.
            apiKey = env["FRIDGE_WIZARD_API_KEY"]
                ?: error("FRIDGE_WIZARD_API_KEY ortam değişkeni zorunludur (ADR-0006 Karar 4)."),
            rateLimitRequests = env["RATE_LIMIT_REQUESTS"]?.toIntOrNull() ?: DEFAULT_RATE_LIMIT_REQUESTS,
            rateLimitWindow = Duration.ofSeconds(
                env["RATE_LIMIT_WINDOW_SECONDS"]?.toLongOrNull() ?: DEFAULT_RATE_LIMIT_WINDOW_SECONDS,
            ),
        )

        const val DEFAULT_PORT = 8080
        const val DEFAULT_RATE_LIMIT_REQUESTS = 30
        const val DEFAULT_RATE_LIMIT_WINDOW_SECONDS = 60L
    }
}

fun main() {
    val config = ServerConfig.fromEnvironment()
    val authenticator = SharedKeyAuthenticator(config.apiKey)
    val rateLimiter = RateLimiter(config.rateLimitRequests, config.rateLimitWindow)
    embeddedServer(Netty, port = config.port) {
        bffModule(
            authenticator = authenticator,
            rateLimiter = rateLimiter,
            recipeGenerator = DeterministicRecipeGenerator(),
        )
    }.start(wait = true)
}

/**
 * Uygulama modülü. Bağımlılıklar dışarıdan verilir; kontrat testleri aynı
 * modülü sahte saat/kota ile kurabilsin diye.
 */
fun Application.bffModule(
    authenticator: ClientAuthenticator,
    rateLimiter: RateLimiter,
    recipeGenerator: RecipeGenerator,
) {
    configureSerialization()
    configureCallLogging()
    configureStatusPages()
    configureRouting(authenticator, rateLimiter, recipeGenerator)
}
