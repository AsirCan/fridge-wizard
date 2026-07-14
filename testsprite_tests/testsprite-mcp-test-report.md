# TestSprite AI Testing Report (MCP)

---

## 1️⃣ Document Metadata
- **Project Name:** BuzdolabiSihirbazi (Fridge Wizard)
- **Date:** 2026-07-14
- **Prepared by:** TestSprite AI Team + Claude (QA)
- **Test Target:** QA contract mock backend (`qa/mock-backend/server.mjs`, port 8090) — implements the planned Phase 4 backend-for-frontend API contract
- **Scope:** Backend API contract validation (10 cloud-sandbox tests)

---

## 2️⃣ Requirement Validation Summary

### Requirement R1 — Service Health & Routing
The API must expose an unauthenticated health probe and handle unknown routes, wrong methods, and wrong content types with structured errors.

#### Test TC001 gethealthendpointreturnsokstatus
- **Test Code:** [TC001_gethealthendpointreturnsokstatus.py](./TC001_gethealthendpointreturnsokstatus.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/b34d168f-9bd5-428c-b248-35d72a16ca3a
- **Status:** ✅ Passed
- **Analysis / Findings:** `GET /health` returns 200 with `status: ok`, correct service name and `schemaVersion: recipe-v1` without authentication — suitable as a load-balancer/liveness probe for the real Phase 4 backend.

#### Test TC010 commoncontenttypeandmethodvalidationreturnsappropriateerrors
- **Test Code:** [TC010_commoncontenttypeandmethodvalidationreturnsappropriateerrors.py](./TC010_commoncontenttypeandmethodvalidationreturnsappropriateerrors.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/36268f35-a30a-4463-b45e-81470962df71
- **Status:** ✅ Passed
- **Analysis / Findings:** 415 for non-JSON Content-Type, 400 `INVALID_JSON` for malformed bodies, 405 for wrong methods, 404 for unknown routes. Error envelope `{error:{code,message}}` is consistent across all failure classes — the Android client can rely on a single error parser.

### Requirement R2 — Recipe Generation (`POST /api/v1/recipes/generate`)
Validated ingredients must produce a schema-complete, localized recipe; invalid input must fail with specific 400 codes (ROADMAP 10.1, 10.4).

#### Test TC002 postapiv1recipesgeneratevalidrequestreturnslocalizedrecipe
- **Test Code:** [TC002_postapiv1recipesgeneratevalidrequestreturnslocalizedrecipe.py](./TC002_postapiv1recipesgeneratevalidrequestreturnslocalizedrecipe.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/461ec620-7d1c-4f18-9dd0-9c5bf36857b7
- **Status:** ✅ Passed
- **Analysis / Findings:** Response contains all required schema fields; `totalTimeMinutes = prepTimeMinutes + cookTimeMinutes` holds; steps are ordered from 1; recipe content (title, steps, warnings) is localized per the `language` field, not just UI strings — matching roadmap principle 4.2.

#### Test TC003 postapiv1recipesgenerateinvalidpayloadreturnsappropriate400errors
- **Test Code:** [TC003_postapiv1recipesgenerateinvalidpayloadreturnsappropriate400errors.py](./TC003_postapiv1recipesgenerateinvalidpayloadreturnsappropriate400errors.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/a8d22570-f973-4bbf-b4bb-0843fa3a5c69
- **Status:** ✅ Passed
- **Analysis / Findings:** All eight 400-class edge cases return their distinct codes: `EMPTY_INGREDIENTS`, `TOO_MANY_INGREDIENTS` (>50), `INVALID_INGREDIENT_NAME`, `NEGATIVE_QUANTITY`, `UNKNOWN_UNIT`, `UNSUPPORTED_LANGUAGE`, `INVALID_SERVINGS` (outside 1–12), `INVALID_MAX_TIME` (outside 5–480). Covers roadmap 10.4 "negative quantities / unknown units" domain validation.

### Requirement R3 — Ingredient Recognition (`POST /api/v1/ingredients/recognize`)
Image input must yield candidates with confidence scoring; low-confidence results must be flagged, never presented as certain (ROADMAP principle 2, section 9.3.4).

#### Test TC006 postapiv1ingredientsrecognizevalidimagereturnscandidates
- **Test Code:** [TC006_postapiv1ingredientsrecognizevalidimagereturnscandidates.py](./TC006_postapiv1ingredientsrecognizevalidimagereturnscandidates.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/421e1259-a857-4413-bea5-9d330263fee9
- **Status:** ✅ Passed
- **Analysis / Findings:** Candidates include localized `displayName`, `rawName`, category, `confidence` in 0..1, `lowConfidence` correctly true iff confidence < 0.6, `source: image`, `userVerified: false`, and `imageRetention: not-stored` (privacy contract per roadmap 9.3.5).

#### Test TC007 postapiv1ingredientsrecognizemissingorinvalidimagebase64returns400
- **Test Code:** [TC007_postapiv1ingredientsrecognizemissingorinvalidimagebase64returns400.py](./TC007_postapiv1ingredientsrecognizemissingorinvalidimagebase64returns400.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/f083ad63-4525-4c8b-8a98-0d269ae59d92
- **Status:** ✅ Passed
- **Analysis / Findings:** Missing/empty image → 400 `MISSING_IMAGE`; non-base64 payload → 400 `INVALID_BASE64`. Malformed media never reaches the (future) AI pipeline.

#### Test TC009 postapiv1ingredientsrecognizepayloadtoolargereturns413
- **Test Code:** [TC009_postapiv1ingredientsrecognizepayloadtoolargereturns413.py](./TC009_postapiv1ingredientsrecognizepayloadtoolargereturns413.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/5bb378b8-0e6d-429c-8965-e5b902e57da7
- **Status:** ✅ Passed
- **Analysis / Findings:** Decoded images over 4 MB are rejected with 413 `PAYLOAD_TOO_LARGE` — enforces the client-side resize/compress requirement (roadmap 9.3.2) at the server boundary and guards Gemini cost (risk table item "Gemini maliyeti").

### Requirement R4 — Security: Auth & Abuse Controls
No endpoint that triggers AI cost may be callable without a valid API key; rate limiting must be signalled with 429 + Retry-After (ROADMAP 10.3).

#### Test TC004 postapiv1recipesgenerateauthenforcementreturns401or403
- **Test Code:** [TC004_postapiv1recipesgenerateauthenforcementreturns401or403.py](./TC004_postapiv1recipesgenerateauthenforcementreturns401or403.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/bf39309b-6d66-4ff9-b673-ca44bba4eaf3
- **Status:** ✅ Passed
- **Analysis / Findings:** Missing key → 401 `MISSING_API_KEY`; wrong key → 403 `INVALID_API_KEY`. Auth is checked before body parsing, so unauthenticated oversized payloads cannot consume parsing resources.

#### Test TC008 postapiv1ingredientsrecognizeauthenforcementreturns401or403
- **Test Code:** [TC008_postapiv1ingredientsrecognizeauthenforcementreturns401or403.py](./TC008_postapiv1ingredientsrecognizeauthenforcementreturns401or403.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/f414a08e-e2a3-413f-b2f1-1943b89a1b41
- **Status:** ✅ Passed
- **Analysis / Findings:** Same enforcement verified independently on the recognition endpoint — both AI-cost endpoints are gated.

#### Test TC005 postapiv1recipesgenerateratelimitsimulationreturns429
- **Test Code:** [TC005_postapiv1recipesgenerateratelimitsimulationreturns429.py](./TC005_postapiv1recipesgenerateratelimitsimulationreturns429.py)
- **Test Visualization and Result:** https://www.testsprite.com/dashboard/mcp/tests/6f27d51c-bce9-4a09-b9e8-0332d375e2d1/7ad88071-ff14-4ddd-bdae-6f2ed45dc50b
- **Status:** ✅ Passed
- **Analysis / Findings:** 429 `RATE_LIMITED` with `Retry-After: 30` header. Gives the Android client a deterministic contract for backoff UI ("try again in N seconds") before the real limiter exists.

---

## 3️⃣ Coverage & Matching Metrics

- **100.00%** of tests passed (10/10, TestSprite cloud sandbox)

| Requirement | Total Tests | ✅ Passed | ❌ Failed |
|---|---|---|---|
| R1 Service health & routing | 2 | 2 | 0 |
| R2 Recipe generation contract | 2 | 2 | 0 |
| R3 Ingredient recognition contract | 3 | 3 | 0 |
| R4 Security: auth & abuse controls | 3 | 3 | 0 |
| **Total** | **10** | **10** | **0** |

---

## 4️⃣ Key Gaps / Risks

1. **[Contract gap — action needed] Turkish measurement units missing.** The unit whitelist is `g, kg, ml, l, adet, piece, tbsp, tsp, cup`. Common Turkish units — `bardak`/`su bardağı`, `yemek kaşığı`, `çay kaşığı`, `diş` (garlic clove), `dilim`, `demet` — are rejected with `UNKNOWN_UNIT`. For a TR-first product this will surface as user-visible failures. Recommendation: extend the canonical unit list (or add a unit-normalization map TR→canonical) in the Phase 4 contract before the real backend is built.
2. **[Test surface] The system under test is the QA contract mock, not the production backend.** These results validate the *API contract and error model*, not Gemini integration, real rate limiting, or real image processing. The same TestSprite plan must be re-run against the real Ktor backend when Phase 4 lands (config and plan are reusable as-is).
3. **[Not yet covered] Timeout/slow-response behavior** (roadmap 10.4) has no deterministic simulation hook yet. Suggest adding `X-Debug-Simulate: timeout` to the mock so client retry/cancel UX can be tested.
4. **[Not yet covered] Prompt-injection sanitization** (roadmap 10.2 guardrails) is not testable on a mock; flag for the real backend's test plan.
5. **[Android client untested by TestSprite] ** The Compose app itself is outside TestSprite's scope (no HTTP surface); it remains covered by local Gradle unit/instrumented tests per TEST_LOG.md.
