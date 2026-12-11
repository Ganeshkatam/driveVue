# driveVue

**Your Drive. Your screen.**

driveVue is a TV-first personal media player for Android TV and Amazon Fire TV. It connects to a user's own Google Drive library, presents a browsable media collection with TMDB metadata, and streams media directly from Drive.

> **Status:** Early-stage project foundation. Architecture and planning documents are committed; working playback and OAuth integration are not yet implemented.

## Product goals

- Browse a personal Google Drive media library on a television.
- Stream supported media directly from Drive without uploading it to a driveVue server.
- Present posters, descriptions, release years, and other metadata using TMDB.
- Provide a 10-foot interface designed for a remote control.
- Use a phone companion flow for Google authorization and optional LAN QR pairing.
- Keep credentials and tokens out of source control.

## Planned stack

| Area | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose for TV |
| Playback | AndroidX Media3 |
| Local persistence | Room |
| Authorization | Google Identity / OAuth 2.0 |
| Cloud library | Google Drive API |
| Metadata | TMDB API |
| Build | Gradle Kotlin DSL |

Technology choices will be validated against current stable Android and provider APIs during implementation.

## Architecture

The application is organized around clear boundaries:

- **Presentation:** TV screens, remote focus, navigation, and view models.
- **Domain:** library, media item, playback, and metadata use cases.
- **Data:** Drive API, TMDB API, Room, and repository implementations.
- **Playback:** Media3 player lifecycle, media source resolution, and playback state.
- **Authorization:** OAuth token acquisition, refresh, revocation, and account state.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

## Security principles

- Use the least-privilege Google Drive scopes that satisfy actual product requirements.
- Do not embed OAuth client secrets, API keys, signing keys, or access/refresh tokens in the repository.
- Treat Drive filenames, metadata, and remote API responses as untrusted input.
- Keep authorization and network access behind repository/data-source boundaries.
- Avoid logging tokens, authorization headers, or private file contents.
- Use HTTPS and validate remote responses before passing media URLs to the player.

## Getting started

This repository is currently a project foundation, not yet a buildable Android application. Android Gradle modules and application code will be added in subsequent implementation steps.

1. Install Android Studio and a compatible JDK.
2. Configure Android SDK and an Android TV emulator or device.
3. Create the Android application modules according to the architecture document.
4. Configure Google OAuth and TMDB credentials using local configuration or CI secrets. Never commit credentials.
5. Implement and test authorization, Drive discovery, metadata enrichment, and playback independently.

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Roadmap](docs/ROADMAP.md)
- [Contributing](CONTRIBUTING.md)
- [Security policy](SECURITY.md)

## License

No open-source license has been selected. The repository's LICENSE file reserves all rights; do not assume the source is available for reuse.
