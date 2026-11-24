package com.fridgewizard.backend

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `Routing.kt` kapı kapsamı ve özellik eşleme sözleşme testi (issue #237, ADR-0026 Karar 2 & 3).
 *
 * ADR-0026 gereği `/health` hariç `/api/v1` altındaki uçların tamamı kimlik
 * doğrulama ve kotadan **önce** sürüm kapısından (`enforceVersionGate` veya
 * `enforceGates`) geçmelidir. Yeni bir uç eklendiğinde kapı unutulursa bu test
 * derleme-test aşamasında yakalar; ayrıca `enforceGates`'e geçirilen [Feature]
 * değerinin enum'daki tel adı ve kanonik yol eşlemesiyle tutarlı olduğunu doğrular.
 */
class RoutingGateCoverageTest {

    private val repoRoot: File by lazy {
        val parent = File("..")
        if (parent.resolve(ROUTING_SOURCE_PATH).isFile) parent else File(".")
    }

    private val routingSource: String by lazy {
        val file = repoRoot.resolve(ROUTING_SOURCE_PATH)
        assertTrue("Routing.kt bulunamadı: ${file.absolutePath}", file.isFile)
        file.readText().replace("\r\n", "\n")
    }

    private val parsedRoutes: List<ParsedRoute> by lazy {
        parseRoutes(routingSource)
    }

    @Test
    fun `tarayici bozulmadi`() {
        assertTrue(
            "Routing.kt uçları ayrıştırılamadı (en az 8 uç beklenir, bulunan: ${parsedRoutes.map { it.signature }})",
            parsedRoutes.size >= 8,
        )
        val paths = parsedRoutes.map { it.path }.toSet()
        assertTrue("/health ucu ayrıştırılmalıydı: $paths", EXEMPT_HEALTH_PATH in paths)
        assertTrue(
            "Feature enum'u en az 4 özellik içermelidir: ${Feature.entries}",
            Feature.entries.size >= 4,
        )
        assertEquals(
            "Feature enum'unda yinelenen wireName olmamalı",
            Feature.entries.size,
            Feature.entries.map { it.wireName }.toSet().size,
        )
        assertEquals(
            "Feature enum'unda yinelenen routePath olmamalı",
            Feature.entries.size,
            Feature.entries.map { it.routePath }.toSet().size,
        )
        for (feature in Feature.entries) {
            assertTrue(
                "${feature.name}.routePath '$API_V1_PREFIX' önekiyle başlamalı: ${feature.routePath}",
                feature.routePath.startsWith(API_V1_PREFIX),
            )
            assertEquals(
                "${feature.name} için wireName ile routePath türetimi tutarlı olmalıdır",
                feature.wireName,
                canonicalWireNameForPath(feature.routePath),
            )
        }
    }

    @Test
    fun `health haric api v1 altindaki her uctaki ilk cagri surum veya ozellik kapisidir`() {
        val violations = findGateOrderViolations(parsedRoutes)
        assertEquals(
            "Routing.kt içinde ilk çağrısı `enforceVersionGate` veya `enforceGates` olmayan " +
                "muaf dışı uçlar var: $violations.\n" +
                "ADR-0026 Karar 2 gereği `/health` dışındaki `/api/v1` altındaki uçların " +
                "tamamında kapı en başta, auth ve kotadan önce çalışmalıdır.",
            emptyList<String>(),
            violations,
        )
    }

    @Test
    fun `enforceGates ile gecirilen Feature her ucta enum tel adi ve yoluyla tutarlidir`() {
        val violations = findFeatureMappingViolations(parsedRoutes)
        assertEquals(
            "Routing.kt ile Feature enum'u arasında uç/özellik eşleme uyumsuzluğu var: $violations",
            emptyList<String>(),
            violations,
        )
    }

    @Test
    fun `tarayici kapisiz veya kapisi ilk satirda olmayan sahte kaynakta kirmiziya doner`() {
        val syntheticSource = """
            package com.fridgewizard.backend

            fun configureSynthetic() {
                routing {
                    get("/health") {
                        call.respond("ok")
                    }
                    // post("/api/v1/commented/line") { call.respond("ok") }
                    /* post("/api/v1/commented/block") { call.respond("ok") } */
                    post("/api/v1/auth/token") {
                        // Başında yorum bulunan geçerli sürüm kapılı uç
                        call.enforceVersionGate(minSupportedVersionCode)
                        val url = "https://ornek.test/a/b"
                        call.respond(url)
                    }
                    post("/api/v1/recipes/generate") {
                        call.enforceGates(
                            minSupportedVersionCode,
                            disabledFeatures,
                            Feature.RECIPES_GENERATE,
                        )
                        call.guard()
                    }
                    post("/api/v1/ungated") {
                        call.guard()
                        call.respond("ok")
                    }
                    get("/api/v1/late-gate") {
                        call.guard()
                        call.enforceVersionGate(minSupportedVersionCode)
                    }
                    post("/api/v1/conditional-gate") {
                        if (true) {
                            call.enforceVersionGate(minSupportedVersionCode)
                        }
                    }
                }
            }
        """.trimIndent()

        val routes = parseRoutes(syntheticSource)
        assertEquals(
            "Yorumlar atlanmalı, gerçek 6 uç ayrıştırılmalıydı",
            listOf(
                "GET /health",
                "POST /api/v1/auth/token",
                "POST /api/v1/recipes/generate",
                "POST /api/v1/ungated",
                "GET /api/v1/late-gate",
                "POST /api/v1/conditional-gate",
            ),
            routes.map { it.signature },
        )

        val violations = findGateOrderViolations(routes)
        assertEquals(
            "Kapısız, geç kapılı ve koşullu kapılı üç uç yakalanmalıydı",
            listOf(
                "POST /api/v1/ungated",
                "GET /api/v1/late-gate",
                "POST /api/v1/conditional-gate",
            ),
            violations,
        )
    }

    @Test
    fun `tarayici yanlis Feature veya eksik ozellik kapisi eslemesinde kirmiziya doner`() {
        val syntheticSource = """
            package com.fridgewizard.backend

            fun configureMismatched() {
                routing {
                    get("/health") { call.respond("ok") }
                    post("/api/v1/recipes/generate") {
                        call.enforceGates(minSupportedVersionCode, disabledFeatures, Feature.RECIPES_IMPORT)
                    }
                    post("/api/v1/recipes/import") {
                        call.enforceVersionGate(minSupportedVersionCode)
                    }
                    post("/api/v1/ingredients/recognize") {
                        call.enforceGates(minSupportedVersionCode, disabledFeatures, Feature.INGREDIENTS_RECOGNIZE)
                    }
                    post("/api/v1/reports") {
                        call.enforceGates(minSupportedVersionCode, disabledFeatures, Feature.REPORTS)
                    }
                }
            }
        """.trimIndent()

        val violations = findFeatureMappingViolations(parseRoutes(syntheticSource))
        assertTrue(
            "Yanlış Feature geçirilen `/api/v1/recipes/generate` yakalanmalıydı: $violations",
            violations.any { it.contains("/api/v1/recipes/generate") && it.contains("RECIPES_IMPORT") },
        )
        assertTrue(
            "Kill switch kapısı eksik `/api/v1/recipes/import` yakalanmalıydı: $violations",
            violations.any { it.contains("/api/v1/recipes/import") },
        )
        assertTrue(
            "Routing.kt'de kendi yoluna bağlanmayan `RECIPES_GENERATE` yakalanmalıydı: $violations",
            violations.any { it.contains("RECIPES_GENERATE") },
        )
    }

    internal sealed interface FirstGateCall {
        data object None : FirstGateCall
        data object VersionGate : FirstGateCall
        data class FeatureAndVersionGate(val featureEnumNames: List<String>) : FirstGateCall
    }

    internal data class ParsedRoute(
        val method: String,
        val path: String,
        val firstGate: FirstGateCall,
    ) {
        val signature: String get() = "$method $path"
    }

    internal companion object {
        const val ROUTING_SOURCE_PATH = "backend/src/main/kotlin/com/fridgewizard/backend/Routing.kt"
        const val EXEMPT_HEALTH_PATH = "/health"
        const val API_V1_PREFIX = "/api/v1/"

        private val ROUTE_DECL_PATTERN = Regex(
            """(?<!\.)\b(get|post|put|delete|patch|head|options)\s*\(\s*"([^"]+)"\s*\)\s*\{""",
        )
        private val FIRST_GATE_CALL_PATTERN = Regex(
            """^(?:call\s*\.\s*)?(enforceVersionGate|enforceGates)\s*\(""",
        )
        private val FEATURE_REF_PATTERN = Regex("""\bFeature\.([A-Z0-9_]+)\b""")

        fun canonicalWireNameForPath(path: String): String =
            path.removePrefix(API_V1_PREFIX).replace('/', '_')

        fun findGateOrderViolations(routes: List<ParsedRoute>): List<String> =
            routes
                .filterNot { it.path == EXEMPT_HEALTH_PATH }
                .filter { it.firstGate == FirstGateCall.None }
                .map { it.signature }

        fun findFeatureMappingViolations(routes: List<ParsedRoute>): List<String> {
            val violations = mutableListOf<String>()
            val wiredFeatures = mutableSetOf<Feature>()

            for (route in routes) {
                if (route.path == EXEMPT_HEALTH_PATH) continue
                val expectedFeature = Feature.fromRoutePath(route.path)

                when (val gate = route.firstGate) {
                    is FirstGateCall.FeatureAndVersionGate -> {
                        if (gate.featureEnumNames.size != 1) {
                            violations.add(
                                "${route.signature}: enforceGates tam olarak bir Feature enum sabiti almalı " +
                                    "(bulunan: ${gate.featureEnumNames})",
                            )
                            continue
                        }
                        val enumName = gate.featureEnumNames.single()
                        val actualFeature = Feature.entries.firstOrNull { it.name == enumName }
                        if (actualFeature == null) {
                            violations.add("${route.signature}: bilinmeyen Feature sabiti '$enumName'")
                            continue
                        }
                        if (actualFeature.routePath != route.path) {
                            violations.add(
                                "${route.signature}: Feature.${actualFeature.name} " +
                                    "('${actualFeature.wireName}' -> ${actualFeature.routePath}) ile eşleşmiyor",
                            )
                            continue
                        }
                        if (canonicalWireNameForPath(route.path) != actualFeature.wireName) {
                            violations.add(
                                "${route.signature}: yol tel adı '${canonicalWireNameForPath(route.path)}' " +
                                    "ile Feature.${actualFeature.name}.wireName='${actualFeature.wireName}' uyumsuz",
                            )
                            continue
                        }
                        wiredFeatures.add(actualFeature)
                    }

                    is FirstGateCall.VersionGate -> {
                        if (expectedFeature != null) {
                            violations.add(
                                "${route.signature}: Feature.${expectedFeature.name} " +
                                    "('${expectedFeature.wireName}') için `enforceVersionGate` yerine " +
                                    "`enforceGates(..., Feature.${expectedFeature.name})` kullanılmalıdır",
                            )
                        }
                    }

                    FirstGateCall.None -> {
                        if (expectedFeature != null) {
                            violations.add(
                                "${route.signature}: Feature.${expectedFeature.name} için kapı eksik",
                            )
                        }
                    }
                }
            }

            val missingFeatures = Feature.entries.filter { it !in wiredFeatures }
            for (feature in missingFeatures) {
                violations.add(
                    "Feature.${feature.name} ('${feature.wireName}' -> ${feature.routePath}) " +
                        "Routing.kt içinde eşleşen bir uca `enforceGates` ile bağlanmamış",
                )
            }

            return violations
        }

        fun parseRoutes(sourceText: String): List<ParsedRoute> {
            val cleaned = stripKotlinComments(sourceText.replace("\r\n", "\n"))
            val routes = mutableListOf<ParsedRoute>()
            for (match in ROUTE_DECL_PATTERN.findAll(cleaned)) {
                val method = match.groupValues[1].uppercase()
                val path = match.groupValues[2]
                val openBraceIndex = match.range.last
                val body = extractBalancedBlock(cleaned, openBraceIndex, '{', '}')
                val trimmedBody = body.trimStart()
                val gateMatch = FIRST_GATE_CALL_PATTERN.find(trimmedBody)
                val firstGate = when (gateMatch?.groupValues?.get(1)) {
                    null -> FirstGateCall.None
                    "enforceVersionGate" -> FirstGateCall.VersionGate
                    "enforceGates" -> {
                        val args = extractBalancedBlock(trimmedBody, gateMatch.range.last, '(', ')')
                        val featureNames = FEATURE_REF_PATTERN.findAll(args)
                            .map { it.groupValues[1] }
                            .toList()
                        FirstGateCall.FeatureAndVersionGate(featureNames)
                    }
                    else -> FirstGateCall.None
                }
                routes.add(ParsedRoute(method = method, path = path, firstGate = firstGate))
            }
            return routes
        }

        /**
         * Kotlin satır yorumlarını ve iç içe blok yorumlarını
         * dize/karakter değişmezlerine dokunmadan temizler.
         */
        fun stripKotlinComments(source: String): String {
            val out = StringBuilder(source.length)
            var i = 0
            val n = source.length
            var blockDepth = 0
            var inLineComment = false
            var inString = false
            var inRawString = false
            var inChar = false

            while (i < n) {
                val c = source[i]
                val next = if (i + 1 < n) source[i + 1] else '\u0000'

                if (inLineComment) {
                    if (c == '\n') {
                        inLineComment = false
                        out.append('\n')
                    }
                    i++
                    continue
                }

                if (blockDepth > 0) {
                    if (c == '/' && next == '*') {
                        blockDepth++
                        i += 2
                    } else if (c == '*' && next == '/') {
                        blockDepth--
                        i += 2
                    } else {
                        if (c == '\n') out.append('\n')
                        i++
                    }
                    continue
                }

                if (inRawString) {
                    if (c == '"' && i + 2 < n && source[i + 1] == '"' && source[i + 2] == '"') {
                        inRawString = false
                        out.append("\"\"\"")
                        i += 3
                    } else {
                        out.append(c)
                        i++
                    }
                    continue
                }

                if (inString) {
                    out.append(c)
                    if (c == '\\' && i + 1 < n) {
                        out.append(source[i + 1])
                        i += 2
                    } else {
                        if (c == '"') inString = false
                        i++
                    }
                    continue
                }

                if (inChar) {
                    out.append(c)
                    if (c == '\\' && i + 1 < n) {
                        out.append(source[i + 1])
                        i += 2
                    } else {
                        if (c == '\'') inChar = false
                        i++
                    }
                    continue
                }

                if (c == '/' && next == '/') {
                    inLineComment = true
                    i += 2
                } else if (c == '/' && next == '*') {
                    blockDepth = 1
                    i += 2
                } else if (c == '"' && i + 2 < n && source[i + 1] == '"' && source[i + 2] == '"') {
                    inRawString = true
                    out.append("\"\"\"")
                    i += 3
                } else if (c == '"') {
                    inString = true
                    out.append(c)
                    i++
                } else if (c == '\'') {
                    inChar = true
                    out.append(c)
                    i++
                } else {
                    out.append(c)
                    i++
                }
            }
            return out.toString()
        }

        private fun extractBalancedBlock(
            source: String,
            openIndex: Int,
            openChar: Char,
            closeChar: Char,
        ): String {
            assertEquals("Açılış karakteri beklenirdi", openChar, source[openIndex])
            var depth = 0
            var i = openIndex
            val n = source.length
            var inString = false
            var inRawString = false
            var inChar = false

            while (i < n) {
                val c = source[i]
                if (inRawString) {
                    if (c == '"' && i + 2 < n && source[i + 1] == '"' && source[i + 2] == '"') {
                        inRawString = false
                        i += 3
                    } else {
                        i++
                    }
                    continue
                }
                if (inString) {
                    if (c == '\\' && i + 1 < n) {
                        i += 2
                    } else {
                        if (c == '"') inString = false
                        i++
                    }
                    continue
                }
                if (inChar) {
                    if (c == '\\' && i + 1 < n) {
                        i += 2
                    } else {
                        if (c == '\'') inChar = false
                        i++
                    }
                    continue
                }

                if (c == '"' && i + 2 < n && source[i + 1] == '"' && source[i + 2] == '"') {
                    inRawString = true
                    i += 3
                } else if (c == '"') {
                    inString = true
                    i++
                } else if (c == '\'') {
                    inChar = true
                    i++
                } else if (c == openChar) {
                    depth++
                    i++
                } else if (c == closeChar) {
                    depth--
                    if (depth == 0) {
                        return source.substring(openIndex + 1, i)
                    }
                    i++
                } else {
                    i++
                }
            }
            error("Kapanmamış '$openChar...$closeChar' bloğu (konum: $openIndex)")
        }
    }
}
