# TurboBrowser

An Android browser and multi-connection accelerated download manager (Kotlin + Jetpack Compose + Material 3 + OkHttp + Room) inspired by UC Browser / UC Turbo.

## Key Features

### 1. Resume Downloads After Link Expiration
- Saves the **originating webpage URL** (`pageUrl`), **HTTP headers** (`Cookie`, `Referer`, `User-Agent`), **file validators** (`ETag`, `Last-Modified`, `totalBytes`), and **exact byte offsets of every parallel segment** in Room SQLite.
- Automatically detects expired links:
  - HTTP `401`, `403`, `410`, `451`
  - HTTP `416` range mismatch during resume
  - Unexpected `text/html` error/redirect page returned for a binary download
  - Server ignoring `Range` header and replying `200 OK` on a non-zero offset
- Preserves all downloaded bytes safely on disk and transitions the task to `EXPIRED` instead of deleting progress.
- Two one-tap recovery flows:
  1. **Refresh in Browser** (UC Browser style): Opens the saved `pageUrl` in a pinned *Link Refresh Mode* tab. Tapping the download button captures the new signed URL + fresh session cookies/headers, validates size & ETag, and resumes from the exact saved byte offsets.
  2. **Paste New Link**: Paste any replacement URL (with optional updated `Referer`/`Cookie`), verify compatibility via `HEAD`/`Range` probe, and resume immediately without re-downloading already-fetched bytes.
- Never silently corrupts a partial file: if the replacement URL reports a different file size or lacks byte-range support, the app warns the user and lets them cancel or restart from 0%.

### 2. Fast Multi-Connection Downloading (Up to 32 Connections)
- Splits files into configurable **1–32 parallel HTTP byte-range connections** (`Range: bytes=start-end`) backed by a high-concurrency OkHttp client (`maxRequests = 128`, `maxRequestsPerHost = 64`, 64-connection pool).
- **Dynamic Work-Stealing**: When a fast connection finishes its segment while another still has ≥ 512 KB left, the slow segment is split in half atomically so all connections stay busy until completion.
- **Zero-merge positional writes**: Writes directly to a pre-sized file via thread-safe `FileChannel.write(buffer, position)` — no temp chunk files or slow merge phase.
- **Live Segmented Progress Bar**: Visualizes every parallel connection's exact byte range and fill state inside the download card, plus an expandable per-thread breakdown (range, downloaded bytes, speed, status).
- Exponential-backoff automatic retries for transient network/5xx errors.
- Foreground Service (`dataSync`) with live aggregate speed, connection count, progress, `Pause All` action, and expired-link / completed alerts.

### 3. Built-in Multi-Tab Web Browser
- WebView browser with smart URL/search omnibox (Google, DuckDuckGo, Bing), multi-tab switcher, bookmarks, Speed Dial home screen, and Mobile/Desktop User-Agent toggle.
- Intercepts downloads from both `DownloadListener` and direct downloadable file links, preserving cookies, `Referer`, and `User-Agent`.

## Project Structure

```text
TurboBrowser/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle/libs.versions.toml
└── app/src/
    ├── main/java/com/turbobrowser/downloader/
    │   ├── TurboBrowserApp.kt
    │   ├── MainActivity.kt
    │   ├── data/
    │   │   ├── db/            # Room AppDatabase & DAOs
    │   │   ├── model/         # Entities & domain models
    │   │   └── preferences/   # DataStore AppSettings
    │   ├── engine/
    │   │   ├── HttpClientProvider.kt
    │   │   ├── LinkExpirationDetector.kt
    │   │   ├── UrlProber.kt
    │   │   ├── SegmentPlanner.kt
    │   │   ├── RefreshValidator.kt
    │   │   ├── MultiConnectionEngine.kt
    │   │   └── DownloadCoordinator.kt
    │   ├── service/
    │   │   └── DownloadService.kt
    │   ├── ui/
    │   │   ├── MainViewModel.kt
    │   │   ├── theme/Theme.kt
    │   │   ├── components/    # SegmentProgressBar & Dialogs
    │   │   └── screens/       # Browser, Downloads, Settings
    │   └── util/Formatters.kt
    └── test/java/com/turbobrowser/downloader/
        ├── SegmentPlannerTest.kt
        ├── LinkExpirationAndRefreshTest.kt
        └── MultiConnectionEngineTest.kt
```

## Build & Test

Requires internet access (for Gradle to download Android Gradle Plugin, Compose, Room, and OkHttp dependencies):

```bash
# Run JVM unit tests (includes MockWebServer multi-connection & 403 expiration-resume tests)
gradle testDebugUnitTest

# Build debug APK
gradle assembleDebug
```

Output APK will be generated at:
`app/build/outputs/apk/debug/app-debug.apk`

You can also open the `TurboBrowser/` folder directly in **Android Studio** (Koala / Ladybug or newer) and click **Run**.

## Settings Defaults
- Default connections per download: **16** (configurable `1–32`)
- Max concurrent downloads: **3** (`1–6`)
- Dynamic work-stealing: **Enabled**
- Auto-retry per segment: **5** (`0–10`)
- Auto-resume on exact browser refresh match: **Enabled**
