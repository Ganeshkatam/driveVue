# Architecture

## 1. System shape

driveVue is a client application. Media bytes should flow from Google Drive to the playback client; there is no driveVue-operated media relay or media storage service in the planned design.

```text
Phone companion (optional)
  └── Google account authorization
        └── Secure handoff / LAN pairing
              └── Android TV app
                    ├── Presentation (Compose for TV)
                    ├── Domain use cases
                    ├── Repository interfaces
                    ├── Data
                    │    ├── Google Drive API
                    │    ├── TMDB API
                    │    └── Room
                    └── Media3 playback
                          └── Google Drive media content
```

The diagram describes intended boundaries, not an implemented connection protocol. The phone-to-TV authorization handoff requires a threat model and a secure, explicit pairing design before implementation.

## 2. Suggested module boundaries

Start with a small number of modules; split further only when ownership or build boundaries justify it.

- `:app-tv`: application entry point, Compose for TV navigation, dependency wiring.
- `:core-model`: immutable domain models and shared result types.
- `:core-domain`: use cases and repository contracts.
- `:data-drive`: Drive API client and Drive-backed repository implementation.
- `:data-metadata`: TMDB client and metadata repository implementation.
- `:data-local`: Room database, DAOs, and local cache.
- `:core-player`: Media3 player integration and playback abstractions.

A phone companion can be a separate application/module later. Do not add it until its authorization and pairing responsibilities are defined.

## 3. Domain model

Keep provider DTOs out of the domain layer. Suggested concepts:

- `MediaItem`: stable app identity, provider file ID, display title, media type, MIME type, size, modified time, and optional metadata.
- `MediaMetadata`: overview, release date/year, poster path, backdrop path, and provider identifier.
- `LibraryEntry`: Drive identity plus user-facing organization data.
- `PlaybackRequest`: media identity and playback options, never a long-lived credential.
- `AccountState`: signed-out, authorizing, authorized, or recoverable error.

Persist only what is needed for local indexing and UX. Keep provider IDs as opaque strings.

## 4. Drive integration

- Use the Google Drive API with the narrowest supported OAuth scope for the library behavior being implemented.
- Model pagination explicitly; do not assume one list response contains the entire library.
- Handle rate limits, transient failures, permission changes, deleted files, and expired authorization.
- Do not infer media content solely from filenames. Use MIME type and validated metadata, with a user-correctable classification path.
- Resolve playable content at playback time where required. Avoid persisting short-lived download URLs.
- Never proxy media through an application-owned backend unless the product requirements are deliberately changed.

Google Drive API behavior and supported media delivery patterns must be verified against current official documentation before selecting the final streaming implementation.

## 5. Playback

Use AndroidX Media3 behind a player-facing interface. The playback layer should own:

- Player creation and release in alignment with the Android lifecycle.
- Mapping supported MIME/container/codec combinations to playback capability.
- Buffering, retry, and recoverable error state.
- Subtitle and audio-track selection where supported.
- Remote-control transport actions and focus behavior.
- Network interruption and app-background behavior.

Do not assume every Drive file is directly playable by Media3. Validate content type, authorization requirements, and supported stream delivery for each supported format.

## 6. Metadata and local cache

TMDB is an enrichment source, not the source of truth for the user's files. Matching should be confidence-aware and allow correction. Respect TMDB attribution and API terms.

Room should cache stable library metadata and user preferences. Use migrations for schema changes, avoid storing secrets, and define cache invalidation for Drive changes and metadata refreshes.

## 7. Phone-to-TV pairing

The phone companion is optional and not a prerequisite for the first TV-only prototype. Before building pairing:

1. Define whether authorization occurs on phone, TV, or both.
2. Use an explicit user-initiated pairing action and short-lived pairing material.
3. Verify both devices are on the intended local network.
4. Authenticate the pairing exchange; do not trust a QR code containing an unprotected bearer token.
5. Expire pairing sessions and provide revocation.
6. Do not expose a general unauthenticated local HTTP server.

Prefer established OAuth device authorization patterns where supported over inventing a custom credential-transfer protocol.

## 8. Error handling and observability

Represent expected failures as typed domain/data errors: authentication required, permission denied, item unavailable, rate limited, unsupported media, network unavailable, and unexpected provider failure. Avoid leaking provider payloads or secrets into user-facing messages and logs.

Add structured, privacy-preserving diagnostics. Never log access tokens, refresh tokens, authorization headers, or private media contents.

## 9. Testing strategy

- Unit tests: use cases, pagination, MIME classification, metadata matching, and state transitions.
- Contract tests: Drive/TMDB response mapping using sanitized fixtures.
- Playback tests: supported and unsupported media fixtures, interruptions, and lifecycle release.
- UI tests: remote navigation, focus restoration, empty/error/loading states.
- Security tests: token redaction, scope validation, pairing expiry, and malformed remote responses.
