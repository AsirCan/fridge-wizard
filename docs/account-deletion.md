# Fridge Wizard — Account and Data Deletion

**Last updated:** `[DATE]`
**Türkçe sürüm:** [hesap-silme.md](hesap-silme.md)
**Privacy policy:** [privacy-policy.md](privacy-policy.md)

> **Placeholders to fill:** `[CONTROLLER]`, `[EMAIL]`, `[DATE]`. Do not
> publish this page before these are filled in.

---

## App and developer details

| | |
|---|---|
| App | **Fridge Wizard** |
| Developer / Data controller | `[CONTROLLER]` |
| Contact | `[EMAIL]` |

## Overview

In this release (**v1.0**), Fridge Wizard does not create user accounts
(Google sign-in is disabled) and our servers maintain no user account table.
Your saved recipes, recipe history, shopping list, pantry and preferences are
stored only on your phone.

## How to delete your data

### 1. In the app (immediate and irreversible)

1. Open **Fridge Wizard**.
2. Go to the **Settings** tab in the bottom navigation bar.
3. Under **Manage data** at the bottom of the screen, tap **"Delete all my data"**.
4. Confirm by tapping **"Delete everything"** in the confirmation dialog.

This immediately and irreversibly deletes all user data stored on your device
(saved recipes, recipe history, shopping list, pantry, preferences, in-session
ingredient list and the in-memory access token).

### 2. By uninstalling the app

Uninstalling **Fridge Wizard** from your Android device settings or home screen
removes all app data stored on the device. If Android cloud backup is enabled,
you can also manage the app's backup in your device's Google backup settings.

### 3. By email request if you have already uninstalled the app

If you have already uninstalled the app and want confirmation or wish to submit
a deletion request, write to `[EMAIL]` with the subject line **"Fridge Wizard —
Data Deletion Request"**.

- **What happens:** Because our servers do not store any user account, email
  address or personal data linked to you or your device, there is no personal
  record on our servers to locate or erase.
- **Response time:** We will respond within **30 days** confirming that no
  account or user-linked data is held on our servers.
- **Exception:** Optional AI content reports submitted from within the app are
  stored without user or device identifiers, so individual reports cannot be
  located or deleted on request; they expire automatically after at most
  **90 days**.

## What is deleted, what is retained, and for how long

| Data | Where | Deletion and retention |
|---|---|---|
| Saved recipes, recipe history (at most 20 entries), shopping list, pantry | Device (Room database) | **Deleted immediately** — irreversibly removed via **"Delete all my data"** or by uninstalling the app |
| Preferences (language, theme, diet tags, allergens, cuisine, kitchen defaults, intro state, aisle settings and learned aisle order) | Device (DataStore) | **Deleted immediately** — removed via **"Delete all my data"** or by uninstalling the app |
| In-session ingredient list / recipe request and access token | Device (memory only) | **Deleted immediately** — never written to disk; access tokens live for at most **15 minutes** anyway |
| Photos (ingredient recognition) | Stored nowhere | Processed in memory only for that analysis and dropped once the response returns; no copy is ever created |
| User account record | **None** | No user account table exists on our servers; nothing to delete |
| Optional AI content reports | Server (Redis) | **Cannot be deleted individually.** Stored without account, device identifier, IP address or your fridge input list; retained solely for AI safety and quality review for at most **90 days**, then deleted automatically on expiry |
| Rate-limit and quota counters | Server (Redis, HMAC-SHA256 hashed) | **Expire automatically (no request needed).** General request rate-limit counters (IP and device/session) expire after **60 seconds**; AI content report rate-limit counters (installation and IP) expire after **1 hour**. The optional long-window account quota (default **24 hours**; configurable to longer windows) applies only when Google sign-in and that server layer are enabled and is inactive in v1.0 |
| Server access logs | Server | In the app's own log entries (request ID, method, path without query string, response code, duration; non-identifying metadata for reports), no field identifies the user; hosting platform request logs (Google Cloud Run / Cloud Logging) may include IP addresses and browser/device information (user-agent) and are automatically deleted at the end of the provider's retention period; these records cannot be searched or deleted by individual |

Because the app has no purchases or billing records, no user data is retained
under legal-retention exemptions.

## Future release note

When optional Google sign-in is enabled in a future release (**v1.1**), an
in-app **"Delete my account"** option will be added to the Account screen
under Settings, and this page will be updated before that release.

## Contact

For all deletion and privacy requests: `[EMAIL]`.
For full details on how data is handled, see our
[Privacy Policy](privacy-policy.md).
