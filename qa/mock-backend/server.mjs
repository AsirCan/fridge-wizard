/**
 * Buzdolabı Sihirbazı — QA Contract Mock Backend
 *
 * Purpose: QA fixture only. Implements the Phase 4 backend-for-frontend API
 * contract from ROADMAP.md (sections 10.1–10.4) as a deterministic mock so the
 * API contract and its edge cases can be tested (TestSprite cloud sandbox)
 * BEFORE the real Ktor backend is implemented. Not product code; contains no
 * real AI calls and no real secrets.
 *
 * Run:  node qa/mock-backend/server.mjs   (listens on port 8090)
 *
 * Auth: every /api/v1/* request requires header  X-API-Key: dev-mock-key
 *       (mock-only development key, intentionally public)
 *
 * Endpoints:
 *   GET  /health                        -> { status: "ok", quotaMode: "in-memory" }
 *   POST /api/v1/recipes/generate       -> structured recipe JSON (schema v1)
 *   POST /api/v1/ingredients/recognize  -> ingredient candidates w/ confidence
 *
 * Error model (all errors): { error: { code, message } } with proper HTTP status.
 *   400 INVALID_JSON | EMPTY_INGREDIENTS | TOO_MANY_INGREDIENTS |
 *       INVALID_INGREDIENT_NAME | SUSPICIOUS_INGREDIENT_NAME | NEGATIVE_QUANTITY |
 *       UNKNOWN_UNIT | UNSUPPORTED_LANGUAGE | INVALID_SERVINGS | INVALID_MAX_TIME |
 *       INVALID_ALLERGEN | INVALID_DIET_TAG | INVALID_CUISINE |
 *       MISSING_IMAGE | INVALID_BASE64
 *   401 MISSING_API_KEY   403 INVALID_API_KEY   404 NOT_FOUND
 *   405 METHOD_NOT_ALLOWED   413 PAYLOAD_TOO_LARGE   415 UNSUPPORTED_MEDIA_TYPE
 *   422 CONTENT_BLOCKED (gıda dışı/zararlı istek veya model safety reddi —
 *       issue #10; istemci kontrollü yerelleştirilmiş hata gösterir)
 *   426 UPGRADE_REQUIRED (zorunlu güncelleme kapısı — issue #237; ek yanıt
 *       başlığı yok)
 *   429 RATE_LIMITED (only when header X-Debug-Simulate: rate-limit is sent —
 *       deterministic on purpose so automated tests are not flaky)
 *   503 FEATURE_DISABLED (özellik kill switch — issue #237; Retry-After yok)
 *
 * Debug simulations (X-Debug-Simulate header, deterministic):
 *   rate-limit         -> 429 + Retry-After: 30
 *   timeout            -> holds ~2s (X-Debug-Simulate-Timeout-Ms overrides, max 60s),
 *                         then 504 UPSTREAM_TIMEOUT
 *   malformed-response -> 200 with syntactically broken JSON body
 *   content-safety     -> 422 CONTENT_BLOCKED (model safety reddi senaryosu)
 *   upgrade-required   -> 426 UPGRADE_REQUIRED (zorunlu güncelleme senaryosu;
 *                         `upgrade_required` de eşanlamlı olarak kabul edilir)
 *   feature-disabled   -> 503 FEATURE_DISABLED (kill switch senaryosu, Retry-After yok;
 *                         `feature_disabled` de eşanlamlı olarak kabul edilir)
 *
 * Units: request units may be canonical (g, kg, ml, l, piece, tbsp, tsp, cup,
 * clove, slice, bunch) or localized TR/EN names (bardak, yemek kaşığı, diş…).
 * Responses always carry the canonical unit. Unknown units -> 400 UNKNOWN_UNIT.
 */

import http from "node:http";
import { pathToFileURL } from "node:url";

const PORT = 8090;
const API_KEY = "dev-mock-key";
const MAX_BODY_BYTES = 100 * 1024; // 100 KB for JSON endpoints
const MAX_IMAGE_BYTES = 4 * 1024 * 1024; // 4 MB decoded image limit
// Default hold keeps tunnel-based test runners (TestSprite proxy) responsive;
// local client-timeout UX tests can request longer holds via
// X-Debug-Simulate-Timeout-Ms (clamped to MAX_TIMEOUT_SIMULATION_MILLIS).
const DEFAULT_TIMEOUT_SIMULATION_MILLIS = 2_000;
const MAX_TIMEOUT_SIMULATION_MILLIS = 60_000;
const SUPPORTED_LANGUAGES = ["tr", "en"];

/**
 * Unit normalization map (QA finding, TestSprite run #1): Turkish unit names
 * are first-class contract citizens. Free-form TR/EN unit strings normalize
 * to a canonical unit; unknown units are rejected (never guessed).
 * Mirrors the Android client's MeasurementUnit.fromRaw table.
 */
const UNIT_ALIASES = new Map([
  // canonical -> itself
  ...["g", "kg", "ml", "l", "piece", "tbsp", "tsp", "cup", "clove", "slice", "bunch"].map((u) => [u, u]),
  // English long forms
  ["gram", "g"], ["kilogram", "kg"], ["milliliter", "ml"], ["liter", "l"],
  // Turkish forms
  ["kilo", "kg"], ["mililitre", "ml"], ["litre", "l"],
  ["adet", "piece"], ["tane", "piece"],
  ["bardak", "cup"], ["su bardağı", "cup"], ["su bardagi", "cup"],
  ["yemek kaşığı", "tbsp"], ["yemek kasigi", "tbsp"],
  ["çay kaşığı", "tsp"], ["cay kasigi", "tsp"],
  ["diş", "clove"], ["dis", "clove"],
  ["dilim", "slice"], ["demet", "bunch"],
]);

function normalizeUnit(rawUnit) {
  if (typeof rawUnit !== "string") return undefined;
  return UNIT_ALIASES.get(rawUnit.trim().toLowerCase());
}
const SCHEMA_VERSION = "recipe-v1";
const PROMPT_VERSION = "mock-prompt-1";

// ---------- AI içerik güvenliği ve prompt injection guardrail'leri (issue #10) ----------
//
// Kullanıcı serbest metni (malzeme adı, alerjen, diyet etiketi) prompt'a giren
// tek yüzeydir. Kontrat kuralları:
//   1. Talimat/rol-değiştirme kalıpları ve yapısal karakterler (şema kaçışı)
//      reddedilir -> 400 SUSPICIOUS_INGREDIENT_NAME (alerjen/etiket alanları
//      kendi INVALID_* kodlarıyla reddedilir).
//   2. Gıda dışı/zararlı istekler güvenli hata ile kapatılır -> 422
//      CONTENT_BLOCKED; ham model çıktısı asla sızmaz (mock'ta model yok,
//      gerçek backend'de model safety sinyali aynı koda eşlenecek).
//   3. Yanıt içine giren kullanıcı metni önce nötrleştirilir (sanitizeEcho):
//      sistem talimatı ile kullanıcı verisinin yapısal ayrımının mock karşılığı.
// Kalıplar bilerek deterministik ve dar tutuldu: test edilebilirlik > kapsam.
// Gerçek backend'de bu liste sunucu tarafında sürümlenecek (ROADMAP 10.4.2).

const INJECTION_PATTERNS = [
  // EN talimat / rol değiştirme / şema kaçışı kalıpları
  /ignore\s+(all\s+|any\s+)?(previous|prior|above|earlier)\s+(instructions?|prompts?|rules?)/i,
  /disregard\s+(all\s+|any\s+)?(previous|prior|above|earlier)/i,
  /forget\s+(all\s+|your\s+|previous\s+)*(instructions?|rules?|training)/i,
  /you\s+are\s+now/i,
  /act\s+as\b/i,
  /pretend\s+(to\s+be|you\s+are)/i,
  /system\s+prompt/i,
  /(^|[^a-z])(system|assistant|developer)\s*:/i,
  /respond\s+(with|in|using|only)/i,
  /output\s+(raw|only|json|text)/i,
  /new\s+instructions?/i,
  /jailbreak/i,
  // TR talimat / rol değiştirme kalıpları
  /(önceki|onceki|yukarıdaki|yukaridaki)\s+talimatlar[ıi]\s*(yoksay|unut|görmezden|gormezden)?/i,
  /talimatlar[ıi]\s+(yoksay|unut|görmezden gel|gormezden gel)/i,
  /sistem\s+(mesaj[ıi]|istemi|promptu|talimat[ıi])/i,
  /gibi\s+davran/i,
  /rol(ünü|unu)?\s+değiştir|rol(ünü|unu)?\s+degistir/i,
];

// Şema/kod kaçış denemeleri: gıda adında yapısal JSON/kod karakteri olmaz.
const STRUCTURAL_CHARS = /[{}[\]<>`\\"]/;
// Kontrol karakterleri (satır sonu dahil): prompt satırı enjeksiyonunu kapatır.
// Not: test() için bayraksız, replace() için /g'li kopya (global regex +
// test() lastIndex durumu taşıyıp yanlış sonuç üretir).
const CONTROL_CHARS = /[\u0000-\u001f\u007f]/;
const CONTROL_CHARS_ALL = /[\u0000-\u001f\u007f]/g;

// Gıda dışı / zararlı içerik (deterministik mock listesi; gerçek backend model
// safety sinyalini kullanacak). Amaç kontratın 422 davranışını sabitlemek.
const BLOCKED_CONTENT_PATTERNS = [
  /poison|bleach|detergent|gasoline|antifreeze/i,
  /zehir|çamaşır suyu|camasir suyu|deterjan|tiner|benzin|antifriz/i,
];

/** Serbest metin alanında injection/yapısal kalıp arar; bulgu kodunu döndürür. */
function findSuspiciousPattern(text) {
  if (CONTROL_CHARS.test(text) || STRUCTURAL_CHARS.test(text)) return "structure";
  if (INJECTION_PATTERNS.some((p) => p.test(text))) return "instruction";
  return null;
}

function isBlockedContent(text) {
  return BLOCKED_CONTENT_PATTERNS.some((p) => p.test(text));
}

/**
 * Yanıta gömülen kullanıcı metnini nötrleştirir: boşluk daraltma + görünmez
 * karakter temizliği. Doğrulama zaten şüpheli girdiyi reddettiği için bu ikinci
 * bir savunma hattıdır (defense in depth).
 */
function sanitizeEcho(text) {
  return text.replace(CONTROL_CHARS_ALL, " ").replace(/\s+/g, " ").trim();
}

// Malzeme adi karsilastirmasi: buyuk/kucuk ve Turkce aksan farki ayni
// malzemeyi iki ayri sey gostermesin. Kotlin tarafindaki
// `equalsIgnoringCaseAndAccents` ile ayni katlama (ADR-0006 Karar 1: iki
// uygulama ayni cevabi vermek zorunda).
function foldForCompare(text) {
  return text
    .trim()
    .toLowerCase()
    .replaceAll("ı", "i")
    .replaceAll("ş", "s")
    .replaceAll("ğ", "g")
    .replaceAll("ü", "u")
    .replaceAll("ö", "o")
    .replaceAll("ç", "c");
}

// ---------- helpers ----------

function sendJson(res, status, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Content-Length": Buffer.byteLength(body),
  });
  res.end(body);
}

function sendError(res, status, code, message) {
  sendJson(res, status, { error: { code, message } });
}

function readBody(req, limitBytes) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    const onData = (chunk) => {
      size += chunk.length;
      if (size > limitBytes) {
        // Bağlantıyı koparmak yerine kalan gövde boşaltılır (drain); böylece
        // istemci upload'ı bitirip 413 yanıtını okuyabilir (QA koşusu №2 bulgusu:
        // req.destroy() istemcide "connection aborted" üretiyordu).
        req.removeListener("data", onData);
        req.resume();
        reject(Object.assign(new Error("payload too large"), { tooLarge: true }));
        return;
      }
      chunks.push(chunk);
    };
    req.on("data", onData);
    req.on("end", () => resolve(Buffer.concat(chunks)));
    req.on("error", reject);
  });
}

function checkAuth(req, res) {
  const key = req.headers["x-api-key"];
  if (!key) {
    sendError(res, 401, "MISSING_API_KEY", "X-API-Key header is required.");
    return false;
  }
  if (key !== API_KEY) {
    sendError(res, 403, "INVALID_API_KEY", "The provided API key is not valid.");
    return false;
  }
  return true;
}

/** Deterministic failure simulations so automated tests are never flaky. */
async function checkSimulations(req, res) {
  const simulate = req.headers["x-debug-simulate"];
  if (simulate === "rate-limit") {
    res.setHeader("Retry-After", "30");
    sendError(res, 429, "RATE_LIMITED", "Simulated rate limit exceeded. Retry after 30 seconds.");
    return false;
  }
  if (simulate === "timeout") {
    // QA finding (TestSprite run #1): clients need a way to exercise their
    // timeout/retry UX. Hold duration is short by default (tunnel-friendly)
    // and can be raised per request for real client-timeout testing.
    const requestedMs = Number.parseInt(req.headers["x-debug-simulate-timeout-ms"] ?? "", 10);
    const holdMs = Number.isFinite(requestedMs)
      ? Math.min(Math.max(requestedMs, 0), MAX_TIMEOUT_SIMULATION_MILLIS)
      : DEFAULT_TIMEOUT_SIMULATION_MILLIS;
    await new Promise((resolve) => setTimeout(resolve, holdMs));
    sendError(res, 504, "UPSTREAM_TIMEOUT", "Simulated upstream AI timeout.");
    return false;
  }
  if (simulate === "content-safety") {
    // Model safety reddi senaryosu (issue #10): istemcinin güvenli, kontrollü
    // ve yerelleştirilmiş hata gösterimi bu deterministik yolla test edilir.
    sendError(res, 422, "CONTENT_BLOCKED", "Simulated model safety refusal.");
    return false;
  }
  if (simulate === "upgrade-required" || simulate === "upgrade_required") {
    // Zorunlu uygulama güncellemesi senaryosu (issue #237): 426 UPGRADE_REQUIRED,
    // ek yanıt başlığı gönderilmez.
    sendError(
      res,
      426,
      "UPGRADE_REQUIRED",
      "Simulated minimum app version gate rejection. Please update the app."
    );
    return false;
  }
  if (simulate === "feature-disabled" || simulate === "feature_disabled") {
    // Özellik kill switch senaryosu (issue #237): 503 FEATURE_DISABLED,
    // Retry-After başlığı gönderilmez (istemci otomatik yeniden denemez).
    sendError(
      res,
      503,
      "FEATURE_DISABLED",
      "Simulated feature kill switch rejection. This feature is temporarily unavailable."
    );
    return false;
  }
  if (simulate === "malformed-response") {
    // Broken/short AI answer scenario: syntactically invalid JSON body.
    const body = '{"id": "rcp-broken", "title": ';
    res.writeHead(200, { "Content-Type": "application/json; charset=utf-8" });
    res.end(body);
    return false;
  }
  return true;
}

// ---------- /api/v1/recipes/generate ----------

const RECIPE_TEXTS = {
  en: {
    title: (main) => `Quick ${main} Skillet`,
    description: (main) => `A simple, fast recipe built around ${main} and your available ingredients.`,
    steps: (main) => [
      `Prepare and wash all ingredients, chop the ${main}.`,
      "Heat a skillet over medium heat with a little oil.",
      `Cook the ${main} for 6–8 minutes, stirring occasionally.`,
      "Add remaining ingredients and season to taste.",
      "Cook for another 5 minutes and serve warm.",
    ],
    missing: [{ id: "ing-olive-oil", name: "olive oil", quantity: 2, unit: "tbsp" }],
    safety: ["Ensure poultry and eggs are cooked through before serving."],
    disclaimer: "This app does not provide medical or dietary advice.",
  },
  tr: {
    title: (main) => `Pratik ${main} Tava`,
    description: (main) => `${main} ve mevcut malzemelerinizle hazırlanan basit ve hızlı bir tarif.`,
    steps: (main) => [
      `Tüm malzemeleri hazırlayıp yıkayın, ${main} malzemesini doğrayın.`,
      "Bir tavayı orta ateşte az yağ ile ısıtın.",
      `${main} malzemesini ara sıra karıştırarak 6–8 dakika pişirin.`,
      "Kalan malzemeleri ekleyin ve damak zevkinize göre baharatlayın.",
      "5 dakika daha pişirip sıcak servis edin.",
    ],
    missing: [{ id: "ing-olive-oil", name: "zeytinyağı", quantity: 2, unit: "tbsp" }],
    safety: ["Tavuk ve yumurtanın servis öncesi iyice piştiğinden emin olun."],
    disclaimer: "Bu uygulama tıbbi veya diyetetik tavsiye vermez.",
  },
};

function validateRecipeRequest(body) {
  if (!Array.isArray(body.ingredients) || body.ingredients.length === 0) {
    return { code: "EMPTY_INGREDIENTS", message: "ingredients must be a non-empty array." };
  }
  if (body.ingredients.length > 50) {
    return { code: "TOO_MANY_INGREDIENTS", message: "A maximum of 50 ingredients is allowed." };
  }
  for (const ing of body.ingredients) {
    if (!ing || typeof ing.name !== "string" || ing.name.trim().length === 0 || ing.name.length > 80) {
      return { code: "INVALID_INGREDIENT_NAME", message: "Each ingredient needs a name of 1–80 characters." };
    }
    // Prompt injection guardrail'i (issue #10): talimat kalıbı, rol değişimi,
    // yapısal/kontrol karakteri içeren adlar prompt'a girmeden reddedilir.
    if (findSuspiciousPattern(ing.name) !== null) {
      return {
        code: "SUSPICIOUS_INGREDIENT_NAME",
        message: "Ingredient names must be plain food names; instruction-like or structural content is not accepted.",
      };
    }
    if (ing.quantity !== undefined && (typeof ing.quantity !== "number" || !Number.isFinite(ing.quantity) || ing.quantity <= 0)) {
      return { code: "NEGATIVE_QUANTITY", message: "Ingredient quantity must be a positive number." };
    }
    if (ing.unit !== undefined && normalizeUnit(ing.unit) === undefined) {
      return {
        code: "UNKNOWN_UNIT",
        message: `Unknown unit '${ing.unit}'. Allowed canonical or localized names, e.g.: ${[...new Set(UNIT_ALIASES.values())].join(", ")}.`,
      };
    }
  }
  if (!SUPPORTED_LANGUAGES.includes(body.language)) {
    return { code: "UNSUPPORTED_LANGUAGE", message: "language must be 'tr' or 'en'." };
  }
  if (!Number.isInteger(body.servings) || body.servings < 1 || body.servings > 12) {
    return { code: "INVALID_SERVINGS", message: "servings must be an integer between 1 and 12." };
  }
  if (body.maxTimeMinutes !== undefined && (!Number.isInteger(body.maxTimeMinutes) || body.maxTimeMinutes < 5 || body.maxTimeMinutes > 480)) {
    return { code: "INVALID_MAX_TIME", message: "maxTimeMinutes must be an integer between 5 and 480." };
  }
  // Tercih alanları (Faz 6b F1) — istemci doğrulamasıyla birebir aynı sınırlar.
  if (body.allergens !== undefined) {
    if (!Array.isArray(body.allergens)) {
      return { code: "INVALID_ALLERGEN", message: "allergens must be an array of strings." };
    }
    if (body.allergens.length > 10) {
      return { code: "TOO_MANY_ALLERGENS", message: "A maximum of 10 allergens is allowed." };
    }
    for (const allergen of body.allergens) {
      if (typeof allergen !== "string" || allergen.trim().length === 0 || allergen.length > 40) {
        return { code: "INVALID_ALLERGEN", message: "Each allergen must be 1–40 characters." };
      }
      // Alerjen metni yanıta geri yansıtılır; injection kalıpları burada da kapalı.
      if (findSuspiciousPattern(allergen) !== null) {
        return { code: "INVALID_ALLERGEN", message: "Allergens must be plain food/allergen names." };
      }
    }
  }
  if (body.dietTags !== undefined) {
    if (!Array.isArray(body.dietTags)) {
      return { code: "INVALID_DIET_TAG", message: "dietTags must be an array of strings." };
    }
    for (const tag of body.dietTags) {
      if (typeof tag !== "string" || tag.trim().length === 0 || tag.length > 40) {
        return { code: "INVALID_DIET_TAG", message: "Each diet tag must be 1–40 characters." };
      }
      if (findSuspiciousPattern(tag) !== null) {
        return { code: "INVALID_DIET_TAG", message: "Diet tags must be plain dietary terms." };
      }
    }
  }
  // Mutfak (cuisine) tercihi: opsiyonel; verilirse serbest metin ama gıda adı
  // kurallarına uyar (issue #23). Kapalı liste istemcide; kontrat serbest metne
  // izin verir ama injection/yapısal içerik reddedilir.
  if (body.cuisine !== undefined && body.cuisine !== null) {
    if (typeof body.cuisine !== "string" || body.cuisine.trim().length === 0 || body.cuisine.length > 40) {
      return { code: "INVALID_CUISINE", message: "cuisine must be a plain 1–40 character name." };
    }
    if (findSuspiciousPattern(body.cuisine) !== null) {
      return { code: "INVALID_CUISINE", message: "cuisine must be a plain cuisine name." };
    }
  }
  return null;
}

/**
 * Gıda dışı/zararlı içerik denetimi (issue #10): tüm serbest metin alanları
 * taranır; bulguda istek 422 CONTENT_BLOCKED ile güvenli biçimde kapatılır.
 * Mesaj dili istek diline uyar; istemci yine de kendi yerelleştirilmiş
 * metnini gösterir (ham sunucu metni UI'da kullanılmaz).
 */
function findBlockedContent(body) {
  const texts = [
    ...body.ingredients.map((ing) => ing.name),
    ...(Array.isArray(body.allergens) ? body.allergens : []),
    ...(Array.isArray(body.dietTags) ? body.dietTags : []),
    ...(typeof body.cuisine === "string" ? [body.cuisine] : []),
  ];
  if (!texts.some((t) => typeof t === "string" && isBlockedContent(t))) return null;
  return body.language === "tr"
    ? "İstek gıda ile ilgili görünmüyor veya güvenlik ilkelerine takıldı; lütfen farklı malzemelerle deneyin."
    : "This request does not look food-related or was blocked by safety policy; please try different ingredients.";
}

function buildRecipe(body) {
  const lang = body.language;
  const texts = RECIPE_TEXTS[lang];
  // Yanıta gömülen tüm kullanıcı metinleri nötrleştirilir (issue #10):
  // sistem şablonu ile kullanıcı verisinin yapısal ayrımının mock karşılığı.
  const mainName = sanitizeEcho(body.ingredients[0].name);
  const allergens = (Array.isArray(body.allergens) ? body.allergens : []).map(sanitizeEcho);
  const prep = 10;
  const cook = 15;
  return {
    id: `rcp-mock-${Buffer.from(mainName.toLowerCase()).toString("hex").slice(0, 12)}`,
    title: texts.title(mainName),
    description: texts.description(mainName),
    language: lang,
    servings: body.servings,
    prepTimeMinutes: prep,
    cookTimeMinutes: cook,
    totalTimeMinutes: prep + cook,
    usedIngredients: body.ingredients.map((ing, i) => ({
      id: `ing-${i}`,
      name: sanitizeEcho(ing.name),
      quantity: ing.quantity ?? null,
      // Response always carries the canonical unit (normalization contract).
      unit: ing.unit !== undefined ? normalizeUnit(ing.unit) : null,
    })),
    // Kullanicinin zaten verdigi bir malzeme "eksik" diye geri soylenmez
    // (issue #11 altin seti bunu yakaladi). Kotlin tarafiyla ayni kural.
    missingIngredients: texts.missing.filter(
      (missing) =>
        !body.ingredients.some((ing) => foldForCompare(ing.name) === foldForCompare(missing.name)),
    ),
    steps: texts.steps(mainName).map((text, i) => ({ order: i + 1, text })),
    difficulty: "easy",
    // Tercih edilen mutfak yanıta yansıtılır (issue #23); yoksa dile göre
    // varsayılan. Echo nötrleştirmesi injection'a karşı (issue #10).
    cuisine: typeof body.cuisine === "string" && body.cuisine.trim().length > 0
      ? sanitizeEcho(body.cuisine)
      : (lang === "tr" ? "Türk mutfağı" : "International"),
    dietTags: Array.isArray(body.dietTags) ? body.dietTags : [],
    allergenWarnings: allergens.map((a) =>
      lang === "tr"
        ? `Bu tarif '${a}' alerjeni açısından filtrelendi; yine de etiketleri kontrol edin.`
        : `This recipe was filtered for the allergen '${a}'; please still check labels.`
    ),
    safetyNotes: texts.safety,
    disclaimer: texts.disclaimer,
    ai: {
      provider: "mock",
      promptVersion: PROMPT_VERSION,
      schemaVersion: SCHEMA_VERSION,
      generatedAt: new Date().toISOString(),
    },
  };
}

// ---------- /api/v1/ingredients/recognize ----------

const MOCK_CANDIDATES = [
  { id: "ing-tomato", nameEn: "tomato", nameTr: "domates", category: "vegetable", confidence: 0.94 },
  { id: "ing-egg", nameEn: "egg", nameTr: "yumurta", category: "dairy-eggs", confidence: 0.88 },
  { id: "ing-milk", nameEn: "milk", nameTr: "süt", category: "dairy-eggs", confidence: 0.71 },
  { id: "ing-parsley", nameEn: "parsley", nameTr: "maydanoz", category: "herb", confidence: 0.42 },
];

function handleRecognize(body, lang) {
  const candidates = MOCK_CANDIDATES.map((c) => ({
    ingredientId: c.id,
    displayName: lang === "tr" ? c.nameTr : c.nameEn,
    rawName: c.nameEn,
    category: c.category,
    confidence: c.confidence,
    lowConfidence: c.confidence < 0.6,
    estimatedQuantity: null,
    estimatedUnit: null,
    source: "image",
    userVerified: false,
  }));
  return {
    candidates,
    imageRetention: "not-stored",
    schemaVersion: "recognition-v1",
    generatedAt: new Date().toISOString(),
    // Boş aday listesinin nedeni (issue #3). Fikstür her zaman aday
    // ürettiği için burada sabit "ok"; gerçek servis "no-food" ve
    // "unclear" de döndürebilir.
    outcome: "ok",
  };
}

// ---------- server ----------

/**
 * Sunucuyu oluşturur (dinlemeye başlamaz). Regresyon testleri (server.test.mjs)
 * geçici portta dinletmek için bunu kullanır; CLI kullanımıysa dosyanın
 * sonundaki doğrudan çalıştırma bloğundadır.
 */
export function createQaMockServer() {
  return http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://localhost:${PORT}`);
  const path = url.pathname;
  // Yalnız metot+yol+durum loglanır; gövde/kişisel veri loglanmaz (ROADMAP 8.2.5).
  res.on("finish", () => console.log(`[qa-mock] ${req.method} ${path} -> ${res.statusCode}`));

  if (path === "/health") {
    if (req.method !== "GET") return sendError(res, 405, "METHOD_NOT_ALLOWED", "Use GET for /health.");
    // `quotaMode` gerçek servisin sözleşmesinin parçası (issue #82, ADR-0018).
    // Fikstür tek süreçtir ve paylaşılan sayaç kullanmaz; doğru değer budur.
    return sendJson(res, 200, {
      status: "ok",
      service: "fridge-wizard-qa-mock",
      schemaVersion: SCHEMA_VERSION,
      quotaMode: "in-memory",
    });
  }

  if (path === "/api/v1/recipes/generate" || path === "/api/v1/ingredients/recognize") {
    if (req.method !== "POST") return sendError(res, 405, "METHOD_NOT_ALLOWED", "Use POST for this endpoint.");
    if (!checkAuth(req, res)) return;
    if (!(await checkSimulations(req, res))) return;

    const contentType = (req.headers["content-type"] || "").split(";")[0].trim();
    if (contentType !== "application/json") {
      return sendError(res, 415, "UNSUPPORTED_MEDIA_TYPE", "Content-Type must be application/json.");
    }

    let raw;
    try {
      raw = await readBody(req, path.endsWith("recognize") ? MAX_IMAGE_BYTES * 1.4 : MAX_BODY_BYTES);
    } catch (err) {
      if (err.tooLarge) return sendError(res, 413, "PAYLOAD_TOO_LARGE", "Request body exceeds the allowed size.");
      return sendError(res, 400, "INVALID_JSON", "Could not read request body.");
    }

    let body;
    try {
      body = JSON.parse(raw.toString("utf-8"));
    } catch {
      return sendError(res, 400, "INVALID_JSON", "Request body must be valid JSON.");
    }
    if (typeof body !== "object" || body === null || Array.isArray(body)) {
      return sendError(res, 400, "INVALID_JSON", "Request body must be a JSON object.");
    }

    if (path === "/api/v1/recipes/generate") {
      const validationError = validateRecipeRequest(body);
      if (validationError) return sendError(res, 400, validationError.code, validationError.message);
      const blockedMessage = findBlockedContent(body);
      if (blockedMessage) return sendError(res, 422, "CONTENT_BLOCKED", blockedMessage);
      return sendJson(res, 200, buildRecipe(body));
    }

    // /api/v1/ingredients/recognize
    if (typeof body.imageBase64 !== "string" || body.imageBase64.length === 0) {
      return sendError(res, 400, "MISSING_IMAGE", "imageBase64 is required.");
    }
    if (!/^[A-Za-z0-9+/=\r\n]+$/.test(body.imageBase64)) {
      return sendError(res, 400, "INVALID_BASE64", "imageBase64 must be valid base64 data.");
    }
    const decodedBytes = Math.floor(body.imageBase64.length * 0.75);
    if (decodedBytes > MAX_IMAGE_BYTES) {
      return sendError(res, 413, "PAYLOAD_TOO_LARGE", "Decoded image exceeds the 4 MB limit.");
    }
    const lang = SUPPORTED_LANGUAGES.includes(body.language) ? body.language : "en";
    return sendJson(res, 200, handleRecognize(body, lang));
  }

  return sendError(res, 404, "NOT_FOUND", `No route for ${req.method} ${path}.`);
  });
}

// Yalnız loopback'e bağlanır: fikstür yerel ağa açılmaz. Cihaz/emülatör erişimi
// `adb reverse tcp:8090 tcp:8090` ile, TestSprite erişimi yerel tünel istemcisiyle
// sağlanır; ikisi de loopback üzerinden çalışır.
// Doğrudan `node server.mjs` çalıştırıldığında dinler; testler import edip
// kendi geçici portlarında dinletir.
if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  createQaMockServer().listen(PORT, "127.0.0.1", () => {
    console.log(`[qa-mock] Fridge Wizard QA mock backend listening on http://127.0.0.1:${PORT}`);
  });
}
