# DriveVue

**Your Drive. Your screen.**

DriveVue is a serverless Bring-Your-Own-Storage (BYOS) media player for **Android TV** (`:app-tv`, `com.drivevue.tv`) paired with an **Android Phone Companion** (`:app-companion`, `com.drivevue.companion`). Users connect their own Google Drive accounts via read-only OAuth (`drive.readonly`), pair over local Wi-Fi using a QR code / 6-digit PIN, browse TMDB-matched posters offline via Room, and stream directly with AndroidX Media3—with no developer-operated backend server.

*(Amazon Fire TV support is planned for a future version; see [docs/ROADMAP.md](docs/ROADMAP.md).)*

## Technology Stack

| Area | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose for TV + Material 3 |
| Playback | AndroidX Media3 (`ExoPlayer` + authenticated HTTP Range streaming) |
| Local Persistence | Room SQLite (`:core:database`) + WorkManager sync |
| Authorization | Google OAuth 2.0 + PKCE (`S256`) + AES-256-GCM Android Keystore |
| Cloud Library | Google Drive API v3 (`files.list`, `drives.list`) |
| Metadata | TMDB API + Coil 3 image caching |
| Build | Gradle Kotlin DSL + Version Catalog (`gradle/libs.versions.toml`) |

## Project Modules

- **`app-tv`**: Android TV Leanback launcher app, D-pad navigation, WorkManager sync, and settings/account disconnect.
- **`app-companion`**: Phone companion app running Chrome Custom Tabs OAuth + PKCE and encrypted LAN QR/PIN handoff.
- **`core/common`, `core/network`, `core/security`, `core/database`, `core/metadata`**: Shared models, Retrofit/OkHttp interceptors, Keystore AES-256-GCM/HMAC crypto, Room schema & migrations, filename parser & TMDB client.
- **`feature/authentication`, `feature/library`, `feature/home`, `feature/details`, `feature/search`, `feature/playback`**: Feature screens, ViewModels, Drive scanner, and Media3 player.

## Setting Up on a New Laptop

1. **Install prerequisites**
   - **JDK 21** (`JAVA_HOME` configured)
   - **Android Studio** with **Android SDK Platform 34** (`compileSdk = 34`, `targetSdk = 34`)

2. **Clone and create `local.properties`**
   ```powershell
   git clone https://github.com/Ganeshkatam/driveVue.git
   cd driveVue
   copy local.properties.example local.properties
   ```
   Fill in your machine-local `local.properties` (this file is gitignored and must never be committed):
   - `sdk.dir` — Android SDK path (Android Studio sets this automatically on open)
   - `GOOGLE_OAUTH_CLIENT_ID` — Android OAuth 2.0 Client ID for `com.drivevue.companion`
   - `TMDB_API_KEY` *(or `TMDB_READ_ACCESS_TOKEN`)* — TMDB API read credential for live movie posters/metadata

3. **Align the Android Debug Keystore SHA-1 (for OAuth sign-in on another machine)**
   - Google OAuth checks both `com.drivevue.companion` and your APK's **SHA-1** fingerprint.
   - On a new laptop, either copy `%USERPROFILE%\.android\debug.keystore` (`~/.android/debug.keystore`) from your primary machine, or add the new laptop's debug SHA-1 in Google Cloud Console:
     ```powershell
     .\gradlew.bat :app-companion:signingReport
     ```

4. **Build, test, and lint**
   ```powershell
   # Run all JVM unit & Robolectric Compose UI tests
   .\gradlew.bat testDebugUnitTest --no-daemon

   # Run Android Lint checks
   .\gradlew.bat :app-tv:lintDebug :app-companion:lintDebug --no-daemon

   # Build debug APKs
   .\gradlew.bat :app-tv:assembleDebug :app-companion:assembleDebug --no-daemon
   ```

   For R8-minified release signing and Google OAuth verification instructions, see [docs/OAUTH_VERIFICATION_AND_RELEASE.md](docs/OAUTH_VERIFICATION_AND_RELEASE.md).

## Security Principles

- Request only least-privilege Google scopes (`https://www.googleapis.com/auth/drive.readonly` plus `openid email profile`).
- Never commit OAuth client secrets (`client_secret_*.json`), `local.properties`, TMDB keys, keystores (`*.jks`, `*.keystore`), or tokens.
- Keep tokens encrypted in Android Keystore AES-256-GCM and omit credentials from QR URIs, URLs, and logs.

## Documentation & Links

- [Architecture](docs/ARCHITECTURE.md)
- [Development Roadmap](docs/ROADMAP.md)
- [Privacy Policy](docs/PRIVACY_POLICY.md)
- [OAuth Verification & Play Release Guide](docs/OAUTH_VERIFICATION_AND_RELEASE.md)
- [Contributing](CONTRIBUTING.md)
- [Security Policy](SECURITY.md)
- Website repository: [Ganeshkatam/drivevue-website](https://github.com/Ganeshkatam/drivevue-website)

## License

All rights reserved. See [LICENSE](LICENSE) for details.
