# Fridge Wizard — Privacy Policy

**Effective date:** `[DATE]`
**Last updated:** `[DATE]`
**Türkçe sürüm:** [gizlilik-politikasi.md](gizlilik-politikasi.md)

> **Placeholders to fill:** `[CONTROLLER]`, `[ADDRESS]`, `[EMAIL]`, `[DATE]`,
> `[HOSTING REGION]`. Do not publish before these are filled in.

---

## In short

Fridge Wizard is an Android app that suggests recipes from the ingredients you
already have.

- **No account needed.** We do not collect your name, email, phone number or
  location.
- **No ads, no analytics, no crash reporting.** The app contains no third-party
  advertising, analytics or crash-reporting software. (For crash information
  sent by the operating system on Play installs, see § 4.)
- **What you save stays on your device.** Recipes, shopping list, pantry and
  preferences live only on your phone; we keep no copy.
- **Photos are never stored.** A photo you take is processed only for that
  analysis — neither on your device nor on our servers.
- **Optional AI content reporting:** If you choose to report an inaccurate or
  inappropriate AI-generated recipe, the report category, your optional comment
  and the reported recipe text are stored on our server without user or device
  identifiers for at most 90 days (§ 3.4).
- **You can erase your device data in one tap.** Settings → "Delete all my data"
  (unlinked AI content reports expire automatically after 90 days; see § 7).

---

## 1. Data controller

| | |
|---|---|
| Controller | `[CONTROLLER]` |
| Address | `[ADDRESS]` |
| Contact | `[EMAIL]` |

We act as "controller" under the GDPR and as *veri sorumlusu* under Turkish
data protection law (KVKK).

## 2. Data that stays on your device

The following is stored **only on your phone**. It is never sent to our servers
and we hold no copy of it.

| Data | Where | How long |
|---|---|---|
| Recipes you saved | App database (Room) | Until you delete it |
| Recipe history | App database | **At most 20 entries**; older ones drop automatically |
| Shopping list | App database | Until you delete it |
| Pantry (ingredients and expiry dates) | App database | Until you delete it |
| Your preferences: recipe language, diet tags, allergens, preferred cuisine | App preferences (DataStore) | Until you delete it |
| Whether you have seen the intro screens | App preferences | Until you delete it |

Uninstalling the app removes all of it.

## 3. Data sent to our servers

Some information is sent to our server (BFF) in order to generate recipes,
recognise ingredients in a photo, import a recipe from a link, and submit an
in-app report about an AI-generated recipe. Recipe generation, photo
recognition and link import requests are not stored on the server; the only
record stored on the server is an optional AI content report that you choose
to submit (§ 3.4 — unlinked to your identity, retained for at most 90 days).

### 3.1 When generating a recipe

Sent: ingredient names, quantities and units; recipe language; number of
servings; and, if set, your time limit, allergens, diet tags and preferred
cuisine.

This information is used to produce the recipe and is **discarded when the
request ends**. It is not written to any database.

### 3.2 When recognising ingredients from a photo

Sent: the photo itself and the recipe language.

How the photo is handled:

1. It is downscaled on your phone (longest edge at most 1280 pixels) and
   compressed as JPEG. This happens **in memory only**; no file is written.
2. It is sent over an encrypted connection to our server and from there to the
   AI provider.
3. It is dropped from memory once the response returns.

To avoid sending the same photo twice in a row, the app keeps at most
**8 results** in the phone's memory for the current session. This cache is
never written to disk and disappears when you close the app.

**Your photo is never stored** — not on your device, not on our servers. See
section 5 for the AI provider's own retention.

### 3.3 When you import a recipe from a link

Sent: the **page address itself** that you paste.

This differs from the other items in this section on one point, and we want to
say it plainly: the address does reach our server. If it didn't, we couldn't
read the page.

How the address is handled:

1. Our server checks the address for safety (`https` only, publicly routable
   addresses only).
2. **Our server** downloads the page — not your phone. This means the recipe
   site you are importing from sees our IP address, not yours.
3. Only the recipe's structured fields (title, ingredients, steps, times,
   servings, image address) are extracted from the page.
4. The page text and the address are dropped from memory as soon as the
   response returns.

**The address is not stored on our servers.** It does not reach our server logs
either: as section 3.6 shows, logs record only the request **path**, not the
body — and the address travels in the body.

If you choose to save the recipe, the source address is stored **on your
phone**, alongside the recipe. That way you can see where a saved recipe came
from and go back to the source. This copy never leaves your device
(section 2).

**Nothing is sent to the AI provider** for this operation; importing reads the
data the page publishes about itself and uses no model.

### 3.4 When reporting AI-generated content

If you report an AI-generated recipe from within the app as harmful,
inappropriate, incorrect, or having a wrong allergen warning, only the following
information is sent to our server:

- **Sent:** the report category (`HARMFUL`, `WRONG_ALLERGEN`, `INAPPROPRIATE`,
  `INCORRECT`, `OTHER`), your optional short comment (at most **500 characters**,
  truncated if longer; please do not include personal information), the reported
  AI recipe text itself (title, description, the recipe's ingredient names and
  amounts, steps, and allergen warnings), plus language, prompt version, and
  schema version.
- **Not sent and not stored:** your fridge/pantry ingredient list, your allergen
  profile, your diet or cuisine preferences, your Google account ID, your email
  address, your device identifier, and your IP address.
- **Purpose, sharing and retention:** this optional report data is collected
  solely to review AI safety and recipe quality, is **never shared with third
  parties**, and is stored unlinked to any user or device in our server store
  (Redis) for at most **90 days**, after which it expires and is deleted
  automatically (TTL). Because the record is not linked to your account or
  device identifier, individual deletion requests cannot be fulfilled.
- **Abuse prevention:** the reporting endpoint uses our existing authentication
  and allows at most **10 reports per hour** per installation. The transient
  session identifier is used only for this hourly rate-limit counter and is
  **never written** to the stored report record.

### 3.5 To prevent abuse

| Data | Purpose | Retention |
|---|---|---|
| App integrity token (Google Play Integrity) | Verify the request really comes from this app | Used at verification time; not stored |
| **Opaque** device identifier derived from that token | Quota tracking | Only during the request; no persistent record |
| Access token | Session authentication | **Phone memory only**, 15 minutes. Never written to disk |
| Quota counter key | Limit excessive usage | The key is turned into an irreversible HMAC-SHA256 digest; general counters live for a **60-second window**, report abuse counters for a **1-hour window**, and the optional long-window account quota (active only when Google sign-in and that server layer are enabled) defaults to a **24-hour window** (configurable to longer windows), then expire on their own |

Your IP address and device identifier are **never stored in plain form** in the
quota counter — only an irreversible digest produced with a secret key, which
expires automatically when the window ends.

### 3.6 Server logs

For each request we record: request id, HTTP method, **path** (without the
query string), response code and duration. For AI content reports we also record
only non-identifying metadata: report id, reason category, language, and
prompt/schema version.

Not recorded: your ingredient names, your photos, recipe contents, your report
comment, the text sent to the AI, or the AI's responses.

Hosting platform request logs (Google Cloud Run / Cloud Logging) may include IP
addresses and browser/device information (user-agent) and are automatically
deleted at the end of the provider's retention period; these records cannot be
searched or deleted by individual.

## 4. Data we do not collect

- Name, email address, phone number
- Location
- Contacts, calendar, files or data belonging to other apps
- Advertising identifier (the app has no ads)
- Analytics or usage statistics
- Crash reports

> **A clarification about crashes and freezes (ANRs).** The app collects no
> crash reports of its own; it contains no library for that purpose. However,
> if you installed the app from Google Play, **your device's operating system**
> may send crash and freeze information to Google, and we see it in the Play
> Console as aggregate statistics and technical error records. The app does not
> collect this data, we do not direct it, and it contains none of your recipes,
> ingredients, photos, or anything identifying you. This transfer is subject to
> your Google account and Play settings on your device.

## 5. Third parties

| Party | What they receive | Why |
|---|---|---|
| **Google — Gemini (AI)** | Your ingredient list and preferences; the photo if you use ingredient recognition | Recipe generation and photo analysis |
| **Google — Play Integrity** | App integrity token | Verify the request comes from the genuine app |
| **Hosting provider** | Transport of server requests | Running the service. Region: `[HOSTING REGION]` |

Your data is **never sold**, never shared for advertising, and never
transferred to anyone outside this table.

Data sent to the AI provider is subject to that provider's own processing and
retention terms. Requests are tied to an anonymous quota identifier rather than
an account; the provider cannot identify you through us.

## 6. About the use of AI

Recipes are produced by an AI model. This means:

- Recipes **may contain mistakes** — quantities, times and cooking temperatures
  are not always correct.
- The app **does not provide medical or dietary advice**. Consult a
  professional for allergies, chronic conditions or special diets.
- We attempt to produce warnings for the allergens you declare, but this is
  **not a safety guarantee**. Always check ingredient labels yourself.
- Food safety notes are general guidance; follow your local food safety rules
  for raw meat, eggs and dairy.

## 7. Deleting your data

For step-by-step deletion instructions and retention details, you can also see
our standalone deletion page: [Account and data deletion](account-deletion.md).

**In the app:** Settings → **"Delete all my data"**. This removes your saved
recipes, recipe history, shopping list, pantry and preferences. The action
**cannot be undone**.

**By uninstalling:** all app data on the device is removed.

**On the server:** we keep no copy of your recipes, lists or pantry, and there
is no user account table. Exception: optional AI content reports that you choose
to submit are stored on the server (Redis) for at most **90 days**; because they
are not linked to your account or device identifier, individual reports cannot
be located or deleted on request and are deleted automatically after 90 days
(§ 3.4). In builds where Google sign-in is enabled, if you signed in with
Google, the server stores only a salted, irreversible hash of your Google
account id inside short-lived access tokens; it is never written to a database.
Rate-limit and quota counter entries expire on their own at the end of their
window: **60 seconds** for general request rate limits, **1 hour** for report
rate limits, and a default of **24 hours** (configurable to longer windows) for
the optional long-window account quota when Google sign-in and that server layer
are enabled (inactive in v1.0).

**By deleting your account (only in builds where Google sign-in is enabled):**
In v1.0 Google sign-in is disabled, so the Account section is hidden in the app
and all local data is deleted via Settings → **"Delete all my data"** above.
When optional Google sign-in is enabled in a future release (v1.1), the
**"Delete my account"** option in the Account screen under Settings will sign
you out on this device and perform the same local deletion. It does not delete
your Google account — that is between you and Google.

### 7.1 What is deleted, what is retained

| Data | Where | On a deletion request |
|---|---|---|
| Saved recipes, history, shopping list, pantry | Device (Room) | **Deleted** — immediately and irreversibly |
| Preferences (language, theme, diet, allergens, cuisine) | Device (DataStore) | **Deleted** |
| In-session ingredient list and recipe request | Device (memory) | **Deleted** — being non-persistent does not justify keeping it |
| Google account email (only when Google sign-in is enabled) | Device (DataStore) | **Deleted** |
| Access token | Device (memory only) | **Deleted**; it lives at most 15 minutes anyway |
| User account record | **None** | There is no user table on our servers; nothing to delete |
| Quota counter key | Server (Redis) | No request needed: it is HMAC-hashed and expires automatically (**60-second window** for general rate limits, **1-hour window** for report rate limits, and default **24-hour window** — configurable to longer windows — for the optional account quota when Google sign-in and that layer are enabled) |
| Server access logs | Server | Request bodies are not logged; the records contain no field identifying you |
| AI content reports | Server (Redis) | **Cannot be deleted individually** (not linked to any account, device ID or user input); retained for at most **90 days** and deleted automatically on expiry |
| Photos | Stored nowhere | Dropped from memory once recognition finishes; no copy is ever created |

**No data category is exempt** for legal-retention reasons; the app has no
purchase or billing records. If that changes, this table is updated before the
deletion promise is.

**By request:** write to `[EMAIL]`. Requests are answered within 30 days.

## 8. Your rights

Under the GDPR and Turkish data protection law you have the right to access
your data, to have it corrected or erased, to restrict processing, to object to
processing, and to data portability.

Because signing in is optional and personal data stays on your device, you can
exercise most of these rights **directly from within the app** (section 7).

Requests: `[EMAIL]`. You also have the right to lodge a complaint with your
national data protection authority, or with the Turkish Personal Data
Protection Authority (KVKK).

## 9. Legal basis (GDPR)

| Processing | Basis |
|---|---|
| Recipe generation and ingredient recognition | Performance of a contract (Art. 6(1)(b)) — delivering the service you asked for |
| Abuse prevention and quota enforcement | Legitimate interest (Art. 6(1)(f)) — keeping the service available and its cost sustainable |
| Reviewing reported AI-generated content | Legitimate interest (Art. 6(1)(f)) — fixing harmful, incorrect or mislabelled allergen AI outputs (stored unlinked to any user/device for at most 90 days) |

## 10. Children's privacy

The app is not directed at children under 13 and does not knowingly collect
data from them.

## 11. Security

- All network traffic is **encrypted with TLS**; unencrypted (HTTP) connections
  are refused by the app.
- The server certificate is **pinned**: an attempt to intercept the connection
  with a forged certificate breaks it.
- Access tokens are never written to disk and expire after 15 minutes.
- No user account table or persistent user profile is kept on the server; the
  only stored records are optional AI content reports that carry no user or
  device identifier and expire automatically after at most 90 days (§ 3.4).

No system is completely secure. To report a vulnerability, see
[SECURITY.md](../SECURITY.md).

## 12. Permissions

The app itself requests these permissions, and all three are optional:

- **Camera** — only to photograph your ingredients. You can enter ingredients
  by hand without granting it.
- **Notifications** — only to show the cooking timer countdown and to alert you
  when the time is up. If you decline, the timer still runs on the cooking
  screen; nothing else changes.
- **Alarms & reminders** (`SCHEDULE_EXACT_ALARM`) — only so the cooking timer
  can alert you **exactly** on time. On Android 13 and above this permission is
  not granted at install; unless you grant it in Settings, the alert is still
  scheduled but may be a few minutes late.

Notifications are produced entirely on your device; their content (recipe title
and step number) never leaves the device and is not sent to any server.

Network access (internet and network state) comes from the libraries the app
uses.

## 13. Changes to this policy

This policy is kept in exact agreement with what the app actually does. Any
feature that changes the data flow — including analytics, crash reporting,
accounts, cloud sync or subscriptions — is written into this document **before**
it ships, and reconciled with the Data Safety form in the Play Console.

For significant changes we will notify you in the app and update the "last
updated" date above.

## 14. Contact

All privacy questions and requests: `[EMAIL]`
