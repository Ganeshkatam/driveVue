# DriveVue — Google OAuth Verification & Play TV Release Guide

## 1. Google OAuth (`drive.readonly`) Verification Checklist

1. **Application Identity & Privacy Policy**
   - Host [PRIVACY_POLICY.md](PRIVACY_POLICY.md) on a verified public HTTPS URL matching your Google Cloud OAuth Consent Screen homepage/privacy policy URL.
   - Ensure the OAuth Consent Screen lists only `openid`, `email`, `profile` (or basic account display) and `https://www.googleapis.com/auth/drive.readonly`.

2. **Scope Justification (`drive.readonly`)**
   - **Why `drive.readonly` (not `drive.file`):** Android TV BYOS users store existing movie collections across folders and Shared Drives created prior to installing DriveVue. `drive.file` only sees files created/opened by the app itself, whereas `drive.readonly` allows read-only listing (`files.list`, `changes.list`) and authenticated HTTP Range streaming (`files.get?alt=media`) without ever requesting write/delete access.
   - **Limited Use Compliance:** All Google Drive access happens client-side on the user's TV/phone; no developer server stores or processes user files or OAuth tokens.

3. **Required OAuth Verification Screencast**
   - Record an unedited screencast showing:
     1. Selecting **Connect Google Account** in `:app-companion` (showing the exact OAuth Client ID and `drive.readonly` consent screen).
     2. Scanning the TV QR code (`drivevue://pair`) to perform the encrypted LAN token handoff.
     3. Discovering videos in `:app-tv` and streaming playback directly from Google Drive.
     4. Disconnecting via **Settings & Account -> Disconnect Google Account** to revoke credentials.

---

## 2. Protected Release Signing & Build Configuration

Release builds enable R8 code shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`) with explicit ProGuard rules in:
- `app-tv/proguard-rules.pro`
- `app-companion/proguard-rules.pro`

Configure signing via protected CI environment variables or local gitignored `local.properties` (never commit keystores or passwords):

| Variable | Purpose |
| :--- | :--- |
| `GOOGLE_OAUTH_CLIENT_ID` | Android OAuth 2.0 Client ID injected into `:app-companion` |
| `TMDB_API_KEY` / `TMDB_READ_ACCESS_TOKEN` | TMDB v3/v4 read credential injected into `:app-tv` |
| `DRIVEVUE_KEYSTORE_PATH` | Path to `.jks` / `.keystore` upload key file |
| `DRIVEVUE_KEYSTORE_PASSWORD` | Keystore password |
| `DRIVEVUE_KEY_ALIAS` | Upload key alias |
| `DRIVEVUE_KEY_PASSWORD` | Upload key password |

### Local Release Build Commands
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
.\gradlew.bat :app-tv:assembleRelease :app-tv:bundleRelease :app-companion:assembleRelease :app-companion:bundleRelease --no-daemon
```

---

## 3. Google Play TV Pre-Submission Checklist

- [ ] TV leanback banner & icon validated on Android TV launcher (`LEANBACK_LAUNCHER`).
- [ ] All interactive navigation tested solely with physical Android TV D-pad remote (no touch assumptions).
- [ ] Real MP4 / MKV hardware decoder & HTTP Range seeking validated on Android TV hardware + Android Profiler memory check.
- [ ] TMDB attribution notice visible in TV UI (`MovieMetadata.TMDB_ATTRIBUTION_NOTICE`).
- [ ] Privacy policy URL live and Google OAuth `drive.readonly` verification approved before switching consent screen from *Testing* to *Production*.
