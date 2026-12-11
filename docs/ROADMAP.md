# DriveVue — Development Roadmap

This roadmap is synchronized with the **DriveVue — User Journey & Architecture** FigJam board (`2ElEtM2yDX6GRGzqRXEXnz`) and tracks verified implementation status across all phases. Items remain unchecked until implemented and tested.

---

## Phase 0 — Product & Architecture Validation

- [x] Finalize serverless BYOS architecture (Android TV / Fire TV + Companion + Google Drive + TMDB + Room + Media3).
- [x] Define threat model for OAuth (`drive.readonly`) and ephemeral LAN QR/PIN pairing.
- [x] Map end-to-end User Journey and System Architecture in FigJam (`DriveVue — User-Journey`).
- [ ] Confirm TMDB API terms, attribution UI requirements, and local build key configuration.
- [ ] Validate Media3 container/codec support matrix on target Android TV and Amazon Fire TV hardware.

---

## Phase 1 — Android Foundation, Google Auth & Secure Pairing

- [x] Create multi-module Gradle Kotlin DSL project (`DriveVue`) with centralized `gradle/libs.versions.toml`.
- [x] Implement AES-256-GCM encryption, HMAC-SHA256 signing, Android Keystore key management, and `EncryptedTokenStorage` (`:core:security`).
- [x] Implement `drivevue://pair` ephemeral `PairingSession`, 5-minute TTL, and `ReplayProtectionManager` (`:feature:authentication`).
- [x] Implement `LocalTokenBrokerServer` on TV and `CompanionPairingClient` over LAN (`:feature:authentication`).
- [x] Implement `TokenRevocationManager` to revoke Google OAuth tokens and wipe local credentials (`Settings and account -> Disconnect account`).
- [x] Build Compose TV QR/PIN pairing screen with D-pad focus states (`:app-tv`) and Companion OAuth/pairing UI (`:app-companion`).
- [x] Verify Phase 1 unit & integration tests (`AesGcmCipherTest`, `PairingSessionTest`, `ReplayProtectionManagerTest`, `LocalTokenBrokerIntegrationTest`, `TokenRevocationManagerTest`).
- [x] Implement real Google OAuth 2.0 + PKCE (`S256`) browser flow via Chrome Custom Tabs on `:app-companion` (with build-time `GOOGLE_OAUTH_CLIENT_ID` support in `local.properties`).
- [ ] Add Hilt dependency injection modules and CI workflow (formatting, lint, unit tests).

---

## Phase 2 — Google Drive Integration (Drive Scanner & Repository)

- [x] Implement `DriveApiService` (`files.list` + Shared Drives `drives.list`) and `DriveAuthInterceptor` (`:core:network`).
- [x] Implement `DriveErrorHandler` (`401`, `403`, `429`, `5xx`, network errors) and bounded exponential-backoff `RetryPolicy`.
- [x] Implement `DriveScanner` with sequential `nextPageToken` pagination, repeated-token loop guard, unique `fileId` deduplication, `incompleteSearch` scoped recovery, and Shared Drive discovery.
- [x] Implement `DriveFileMapper` validating `id`, `name`, `video/*` MIME types, safe null handling for missing file sizes, and retaining `driveId` + `parents`.
- [x] Implement Room `DriveVueDatabase`, `DriveFileEntity`, `SyncStateEntity`, `DatabaseConverters`, and transactional `DriveFileDao` (`:core:database`).
- [x] Implement `DriveRepositoryImpl`, `SecureDriveAuthBridge`, `ScanDriveLibraryUseCase`, and `LibraryViewModel` with Flow-based progress (`:feature:library`).
- [x] Verify all 15+ Drive scanner, repository, error, cancellation, and ViewModel tests (`DriveApiServiceTest`, `DriveAuthInterceptorTest`, `DriveErrorHandlerTest`, `DatabaseConvertersTest`, `DriveFileMapperTest`, `DriveScannerAndRepositoryTest`, `LibraryViewModelTest`).

---

## Phase 3 — Automatic Movie Metadata (TMDB Matching)

- [x] Implement filename normalizer (strip resolution, source, audio/video codecs; extract title and release year).
- [x] Implement TMDB REST API client (`search/movie`, `movie/{id}`, genre list) and attribution notice.
- [x] Implement confidence-based matching engine and manual match correction workflow (`Match TMDB metadata` journey step).
- [x] Cache normalized movie metadata, genres, posters, and backdrops in Room + Coil 3.
- [x] Add unit and MockWebServer contract tests for filename parsing and TMDB matching.

---

## Phase 4 — Netflix-Style Compose TV Interface *(Next)*

- [ ] Implement splash & onboarding check (`TV already paired?` -> pairing or library).
- [ ] Implement Home screen with hero banner, Continue Watching, Recently Added, Popular Movies, and Genre rows (`Browse Home and movie rows`).
- [ ] Implement empty library guidance and rescan trigger (`Videos found? -> No -> Show empty library and rescan help`).
- [ ] Implement Movie Details screen (`Open movie details -> Play / Resume`), Search interface, and Settings/Disconnect screen (`Settings and account -> Disconnect account?`).
- [ ] Add D-pad focus navigation, focus animations, and Compose UI tests.

---

## Phase 5 — Media3 Video Player

- [ ] Integrate AndroidX Media3 (`ExoPlayer`) with Google Drive authenticated `DataSource` supporting HTTP `Range` seeking.
- [ ] Support MP4, MKV, and device-supported AVI containers without hardcoding unsupported codecs.
- [ ] Implement playback controls, audio track selection, subtitle selection/rendering, and playback speed (`Use playback controls and tracks`).
- [ ] Implement local watch-progress saving and automatic resume (`Save watch progress locally -> Continue Watching`).
- [ ] Implement recoverable playback error handling and unsupported-codec/network guidance (`Playback supported? -> No -> Show codec or network guidance`).

---

## Phase 6 — Local Database Synchronization & Offline Support

- [ ] Expand Room schema (`movies`, `watch_progress`, `genres` alongside `drive_files` and `sync_state`).
- [ ] Implement WorkManager background incremental Drive synchronization.
- [ ] Ensure full offline browsing of cached metadata and watch history.
- [ ] Add Room schema migration tests.

---

## Phase 7 — Amazon Fire TV Compatibility

- [ ] Ensure TV target (`:app-tv`) has zero mandatory Google Play Services runtime dependencies.
- [ ] Validate Fire OS D-pad remote key mapping, hardware media decoders, and companion pairing on Fire TV.
- [ ] Prepare Amazon Appstore packaging configuration.

---

## Phase 8 — Testing, Security Audit & Release

- [ ] Run end-to-end playback stress tests, large-library pagination tests (1,000+ items), and network interruption tests.
- [ ] Run memory and performance profiling on TV hardware.
- [ ] Complete privacy policy, Google OAuth verification (`drive.readonly`), and release signing via protected CI secrets.
- [ ] Build release APK/AAB for Google Play TV and Amazon Appstore submission.
