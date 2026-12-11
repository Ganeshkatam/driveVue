# DriveVue Privacy Policy

**Effective Date:** December 11, 2026

DriveVue ("the Application") is a serverless personal media client for Android TV (`com.drivevue.tv`) paired with an Android phone companion (`com.drivevue.companion`). **DriveVue does not operate any developer-owned backend server, database, analytics tracker, ad network, or media relay.**

---

## 1. Data Accessed & Used

### A. Google Account & Google Drive (`drive.readonly`)
- **Scope Requested:** `https://www.googleapis.com/auth/drive.readonly`
- **Purpose:** Used strictly on your devices to discover video files in your Google Drive (My Drive and authorized Shared Drives) and stream media bytes directly from Google Drive to Media3 on your TV.
- **No Write Access:** DriveVue never requests write or delete permissions and never modifies, renames, uploads, or deletes your Google Drive files.

### B. TMDB Movie Metadata API
- **Data Sent:** Cleaned movie titles and optional release years parsed from video filenames (e.g., `"Dune"` and `2021`). Full Google Drive file IDs, Drive folder paths, user email addresses, and OAuth tokens are **never** sent to TMDB.
- **Attribution:** This product uses the TMDB API but is not endorsed or certified by TMDB.

---

## 2. How Tokens & Data Are Stored

- **OAuth Tokens:** Encrypted on-device using AES-256-GCM backed by Android Keystore hardware/TEE key management (`EncryptedTokenStorage`). Tokens are never embedded in QR codes, URLs, logs, or analytics.
- **Local Network Pairing:** Phone-to-TV token transfer occurs strictly over your local Wi-Fi network using an ephemeral 256-bit session key (`AES-256-GCM` with `sessionId` AAD + `HMAC-SHA256` signature + 5-minute TTL + nonce replay protection).
- **Local Media Cache (`Room` & Coil 3):** Video metadata, genre labels, poster/backdrop thumbnails (64 MiB disk cache), and watch progress resume timestamps remain stored locally on your Android TV.

---

## 3. Data Sharing & Third Parties

DriveVue does **not** sell, rent, or transfer Google user data to any developer server, advertiser, or third party. Direct network requests occur solely between your device and:
1. Google OAuth (`accounts.google.com`, `oauth2.googleapis.com`)
2. Google Drive API (`www.googleapis.com/drive/v3/`)
3. The Movie Database (`api.themoviedb.org`, `image.tmdb.org`)

---

## 4. Revocation & Data Deletion

You can revoke DriveVue's access at any time by:
1. Opening **Settings & Account -> Disconnect Google Account** in DriveVue TV (revokes the OAuth token via Google's revocation endpoint, destroys the Android Keystore encryption key, cancels background WorkManager sync, and wipes all cached Room tables), **or**
2. Removing DriveVue under **Google Account -> Security -> Third-party apps & services**.
