# DriveVue — Architecture

## 1. System Shape & Serverless Topology

DriveVue is a serverless BYOS (Bring Your Own Storage) client application for Android TV and Amazon Fire TV. Media bytes stream directly from Google Drive to the Media3 playback client; there is no DriveVue-operated backend, database server, or media relay.

```mermaid
flowchart LR
    Phone["Companion Phone App\n(Google OAuth + Consent)"] -->|"QR + Wi-Fi LAN (no cable)"| LAN(("Wi-Fi LAN"))
    LAN --> Broker["Ephemeral TV Pairing Broker\n(Short-lived challenge + replay protection)"]
    Phone -->|"Encrypted AES-256-GCM + HMAC payload"| Handoff["Encrypted Token Handoff"]
    Broker --> Handoff
    Handoff --> Vault[("Android Keystore\nToken Vault")]
    TV["Android TV / Fire TV\nDriveVue Client"] -->|"Read/decrypt credentials"| Vault
    TV -->|"HTTPS paginated scan"| Drive[["Google Drive API v3\n(files.list + drives.list)"]]
    Drive -->|"Video metadata & byte-range stream"| TV
    TV -->|"Read/write library & progress"| Room[("Room Local Cache\n(drive_files + sync_state)")]
    TV -->|"Metadata & artwork lookup"| TMDB[["TMDB API"]]
    TV --> Media3["Media3 Playback\n(Tracks, subtitles, resume)"]
    Drive -->|"Internet required (HTTP Range)"| Media3
```

### Runtime Component Boundaries (Synced with FigJam Board)

- **Client Applications**:
  - `DriveVue TV App` (`:app-tv`): TV-first Compose UI, D-pad focus navigation, pairing screen, library browsing, details, and Media3 playback.
  - `Companion Phone App` (`:app-companion`): Phone-side Google OAuth authorization (`drive.readonly`) and QR/URI pairing transmitter.
- **Application Runtime**:
  - `TV Local Pairing Broker` (`LocalTokenBrokerServer`): Ephemeral LAN HTTP server accepting encrypted token bundles with nonce replay protection and session expiry.
  - `Companion OAuth Client` (`GoogleAuthManager` + `CompanionPairingClient`): Acquires tokens via offline consent and transmits encrypted payloads over LAN.
  - `TV Library and Playback Runtime`: Coordinates `DriveScanner`, `DriveRepository`, TMDB metadata matching, Room caching, and Media3 streaming.
- **Persistence & External Services**:
  - `Keystore-Backed Token Vault` (`:core:security`): Hardware/TEE-backed AES-256-GCM encrypted token storage.
  - `Room Library and Progress` (`:core:database`): Persistent local index keyed by Google Drive `fileId`.
  - `Google OAuth`, `Google Drive API v3`, and `TMDB API`.

---

## 2. User Journey Flows (Synced with FigJam Board)

```mermaid
flowchart TD
    Start(["Open DriveVue"]) --> Welcome["Welcome and onboarding"]
    Welcome --> Paired{"TV already paired?"}

    Paired -->|"No"| QR["Show pairing QR and PIN"]
    QR --> Companion["Open companion app and scan QR"]
    Companion --> Approved{"Google Drive access approved?"}
    Approved -->|"No"| Auth["Authorize drive.readonly"]
    Auth --> Handoff["Secure local token handoff"]
    Approved -->|"Yes"| Handoff
    Handoff --> Verified{"Pairing verified?"}
    Verified -->|"No"| Retry["Retry pairing"]
    Retry --> QR
    Verified -->|"Yes"| OpenLib["Open movie library"]

    Paired -->|"Yes"| OpenLib
    OpenLib --> Scan["Scan Google Drive videos"]
    Scan --> Found{"Videos found?"}
    Found -->|"No"| Empty["Show empty library and rescan help"]
    Empty --> Scan
    Found -->|"Yes"| TMDB["Match TMDB metadata"]
    TMDB --> Browse["Browse Home and movie rows"]

    Browse --> Details["Open movie details"]
    Details --> PlayChoice{"Select Play or Resume?"}
    PlayChoice -->|"Play or Resume"| Stream["Stream from Google Drive"]
    Stream --> Supported{"Playback supported?"}
    Supported -->|"No"| Guidance["Show codec or network guidance"]
    Guidance --> Details
    Supported -->|"Yes"| Controls["Use playback controls and tracks"]
    Controls --> SaveProg["Save watch progress locally"]
    SaveProg --> Continue["Continue Watching"]
    Continue --> Browse

    Browse --> Settings["Settings and account"]
    Settings --> Disconnect{"Disconnect account?"}
    Disconnect -->|"No"| Browse
    Disconnect -->|"Yes"| Revoke["Revoke access and clear local credentials"]
    Revoke --> Return(["Return to welcome"])
```

---

## 3. Gradle Multi-Module Layout

Current modules implemented in the repository:

- `:app-tv` (`com.drivevue.tv`): Android TV / Fire TV application entry point, Compose for TV theme, D-pad login & pairing UI.
- `:app-companion` (`com.drivevue.companion`): Phone companion app for Google OAuth sign-in and LAN pairing transmission.
- `:core:common` (`com.drivevue.core.common`): Shared domain models (`AuthTokenBundle`, `UserAccount`, `DriveError`, `NetworkResult`, `DispatcherProvider`).
- `:core:security` (`com.drivevue.core.security`): `AesGcmCipher`, `HmacSigner`, `SafeBase64`, `AndroidKeystoreManager`, `EncryptedTokenStorage`.
- `:core:network` (`com.drivevue.core.network`): `DriveApiService`, `DriveAuthInterceptor`, `DriveNetworkModule`, `DriveErrorHandler`, `RetryPolicy`, `NetworkUtils`.
- `:core:database` (`com.drivevue.core.database`): `DriveVueDatabase`, `DriveFileEntity`, `SyncStateEntity`, `DriveFileDao`, `DatabaseConverters`.
- `:feature:authentication` (`com.drivevue.feature.authentication`): `PairingSession` (`drivevue://pair`), `ReplayProtectionManager`, `QrCodeGenerator`, `LocalTokenBrokerServer`, `CompanionPairingClient`, `TokenRevocationManager`, `TvAuthViewModel`.
- `:feature:library` (`com.drivevue.feature.library`): `DriveVideo`, `SharedDrive`, `DriveScanProgress`, `DriveFileMapper`, `DriveScanner`, `DriveRepositoryImpl`, `SecureDriveAuthBridge`, `ScanDriveLibraryUseCase`, `LibraryViewModel`.

Planned modules for upcoming phases:

- `:core:metadata`: TMDB API client, filename normalizer, confidence-based matcher, poster/backdrop cache.
- `:feature:home`, `:feature:details`, `:feature:search`, `:feature:playback`: Netflix-style TV UI rows, movie details, search, and Media3 streaming engine.

---

## 4. Drive Integration & Discovery

- **Least-Privilege Scope**: Requests `https://www.googleapis.com/auth/drive.readonly` via companion OAuth.
- **Pagination & Shared Drives**:
  - `DriveScanner` queries `GET /drive/v3/files` (`mimeType contains 'video/' and trashed = false`, `pageSize=1000`, `corpora=allDrives`, `includeItemsFromAllDrives=true`, `supportsAllDrives=true`) and follows `nextPageToken` sequentially with a repeated-token loop guard.
  - When `incompleteSearch=true` is reported (or explicit per-drive mode is requested), the scanner performs scoped recovery: scanning `corpora=user`, discovering accessible Shared Drives via `GET /drive/v3/drives`, and scanning each Shared Drive with `corpora=drive` and `driveId`.
  - Files retain `driveId` and `parents` and are deduplicated by unique Google Drive `fileId`.
- **Error Handling & Bounded Retries**:
  - `DriveErrorHandler` classifies `401`, `403` (permission vs quota vs transient rate limit), `429` (`Retry-After`), `5xx`, and network I/O errors, while propagating `CancellationException` immediately.
  - `401` / `invalid_grant` triggers `SecureDriveAuthBridge` reauthorization and clears revoked credentials so stale tokens cannot remain usable.
  - Failed or cancelled scans never overwrite cached Room records or mark `sync_state` as `COMPLETED`.

---

## 5. Phone-to-TV Local Pairing Security

1. TV starts an ephemeral `LocalTokenBrokerServer` on the local Wi-Fi/LAN interface and generates a 5-minute `PairingSession` (`sessionId`, 256-bit `sessionKeyBase64`, `ipAddress`, `port`, 6-digit fallback `pin`, `nonce`, `expiresAtEpochMs`).
2. TV displays a ZXing QR code encoding `drivevue://pair?...` (containing only the ephemeral session key and endpoint — never OAuth tokens).
3. Companion phone app encrypts the `AuthTokenBundle` + `UserAccount` using AES-256-GCM with `sessionId` bound as AAD, signs `(encryptedPayload + nonce + timestamp)` with HMAC-SHA256, and posts to `/api/pair`.
4. TV verifies session ID, `ReplayProtectionManager` (one-time nonce + clock drift window + expiry), and HMAC signature before decrypting and persisting into `EncryptedTokenStorage`.
5. `TokenRevocationManager` supports disconnecting by calling Google's OAuth revocation endpoint and wiping local Keystore keys and encrypted preferences.

---

## 6. Metadata, Playback & Offline Cache (Upcoming Phases)

- **Metadata (`TMDB API`)**: TMDB enriches Drive files with posters, backdrops, overviews, and genres without ever replacing Google Drive `fileId` as the primary key. Matching is confidence-scored with manual match correction.
- **Local Cache (`Room`)**: Caches `drive_files`, `movies`, `watch_progress`, `genres`, and `sync_state` for offline browsing. Schema updates use explicit Room migrations.
- **Playback (`AndroidX Media3`)**: Streams directly from Google Drive using an authenticated `DataSource` with HTTP `Range` requests, audio/subtitle track selection, watch progress saving, and codec/network recovery guidance.

---

## 7. Testing Strategy

- **Unit & Integration Tests**:
  - Security & crypto (`AesGcmCipherTest`), pairing protocol & replay defense (`PairingSessionTest`, `ReplayProtectionManagerTest`, `LocalTokenBrokerIntegrationTest`, `TokenRevocationManagerTest`).
  - Drive network & error classification (`DriveApiServiceTest`, `DriveAuthInterceptorTest`, `DriveErrorHandlerTest` with `MockWebServer`).
  - Database converters & Drive library scanning (`DatabaseConvertersTest`, `DriveFileMapperTest`, `DriveScannerAndRepositoryTest`, `LibraryViewModelTest`).
- **Planned UI & Device Tests**: Compose TV D-pad focus navigation, Room migration tests, Media3 seeking/track switching, and physical Android TV / Fire TV validation.
