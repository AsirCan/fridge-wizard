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
 *   GET  /health                        -> { status: "ok" }
 *   POST /api/v1/recipes/generate       -> structured recipe JSON (schema v1)
 *   POST /api/v1/ingredients/recognize  -> ingredient candidates w/ confidence
 *
 * Error model (all errors): { error: { code, message } } with proper HTTP status.
 *   400 INVALID_JSON | EMPTY_INGREDIENTS | TOO_MANY_INGREDIENTS |
 *       INVALID_INGREDIENT_NAME | NEGATIVE_QUANTITY | UNKNOWN_UNIT |
 *       UNSUPPORTED_LANGUAGE | INVALID_SERVINGS | INVALID_MAX_TIME |
 *       MISSING_IMAGE | INVALID_BASE64
 *   401 MISSING_API_KEY   403 INVALID_API_KEY   404 NOT_FOUND
 *   405 METHOD_NOT_ALLOWED   413 PAYLOAD_TOO_LARGE   415 UNSUPPORTED_MEDIA_TYPE
 *   429 RATE_LIMITED (only when header X-Debug-Simulate: rate-limit is sent —
 *       deterministic on purpose so automated tests are not flaky)
 */

import http from "node:http";

const PORT = 8090;
const API_KEY = "dev-mock-key";
const MAX_BODY_BYTES = 100 * 1024; // 100 KB for JSON endpoints
const MAX_IMAGE_BYTES = 4 * 1024 * 1024; // 4 MB decoded image limit
const SUPPORTED_LANGUAGES = ["tr", "en"];
const KNOWN_UNITS = ["g", "kg", "ml", "l", "adet", "piece", "tbsp", "tsp", "cup"];
const SCHEMA_VERSION = "recipe-v1";
const PROMPT_VERSION = "mock-prompt-1";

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
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > limitBytes) {
        reject(Object.assign(new Error("payload too large"), { tooLarge: true }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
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

function checkSimulations(req, res) {
  if (req.headers["x-debug-simulate"] === "rate-limit") {
    res.setHeader("Retry-After", "30");
    sendError(res, 429, "RATE_LIMITED", "Simulated rate limit exceeded. Retry after 30 seconds.");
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
    if (ing.quantity !== undefined && (typeof ing.quantity !== "number" || !Number.isFinite(ing.quantity) || ing.quantity <= 0)) {
      return { code: "NEGATIVE_QUANTITY", message: "Ingredient quantity must be a positive number." };
    }
    if (ing.unit !== undefined && !KNOWN_UNITS.includes(ing.unit)) {
      return { code: "UNKNOWN_UNIT", message: `Unknown unit '${ing.unit}'. Allowed: ${KNOWN_UNITS.join(", ")}.` };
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
  return null;
}

function buildRecipe(body) {
  const lang = body.language;
  const texts = RECIPE_TEXTS[lang];
  const mainName = body.ingredients[0].name.trim();
  const allergens = Array.isArray(body.allergens) ? body.allergens : [];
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
      name: ing.name.trim(),
      quantity: ing.quantity ?? null,
      unit: ing.unit ?? null,
    })),
    missingIngredients: texts.missing,
    steps: texts.steps(mainName).map((text, i) => ({ order: i + 1, text })),
    difficulty: "easy",
    cuisine: lang === "tr" ? "Türk mutfağı" : "International",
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
  };
}

// ---------- server ----------

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://localhost:${PORT}`);
  const path = url.pathname;

  if (path === "/health") {
    if (req.method !== "GET") return sendError(res, 405, "METHOD_NOT_ALLOWED", "Use GET for /health.");
    return sendJson(res, 200, { status: "ok", service: "fridge-wizard-qa-mock", schemaVersion: SCHEMA_VERSION });
  }

  if (path === "/api/v1/recipes/generate" || path === "/api/v1/ingredients/recognize") {
    if (req.method !== "POST") return sendError(res, 405, "METHOD_NOT_ALLOWED", "Use POST for this endpoint.");
    if (!checkAuth(req, res)) return;
    if (!checkSimulations(req, res)) return;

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

server.listen(PORT, () => {
  console.log(`[qa-mock] Fridge Wizard QA mock backend listening on http://localhost:${PORT}`);
});
