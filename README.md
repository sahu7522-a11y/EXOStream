# ✰ĖӾØ✰ — Online Hybrid Video Streaming App

A modern **Kotlin + Jetpack Compose + Media3 ExoPlayer + Hybrid WebView** Android video streaming app (`com.exo.stream`) designed with a sleek dark YouTube Premium-style interface, seamless **Picture-in-Picture (PiP)**, drag-down **Mini-Player**, continuous **Background Audio**, **Black-Screen Audio Mode** with live visualizer, **8× pinch-to-zoom**, **Watch History with Resume**, **Google Sign-In**, **Offline Downloads**, and **In-Place App Updates**.

## Features Included

1. **Branding & Dark Layout**
   - Custom `✰ĖӾØ✰` branding, adaptive launcher icon, and AMOLED dark palette.
   - Smooth **auto-hiding search bar** synced with list scrolling, WebView scrolling, and playback.
   - **Google Sign-In** (both persistent WebView YouTube/Google session out of the box AND optional native Credential Manager OAuth Web Client ID).
   - **Watch History with Resume** backed by persistent SQLite (`ExoDatabase`).
   - **Big-Screen Progress Bar** with buffer indicator, drag scrubbing, live preview timestamp bubble, and `Fit / Fill / 16:9` framing (no forced crop or stretch).

2. **Player Controls**
   - `-10s` / `+10s` seek buttons + double-tap left/right seek gestures.
   - `Prev` / `Next` queue & WebView navigation buttons.
   - **Quality** selector (`Auto`, `1080p`, `720p`, `480p`, `360p`, `240p`, `144p`) + **Data Saver Mode**.
   - Smooth **1×–8× Pinch-to-Zoom** with clamped panning and one-tap reset pill.

3. **Zero-Black-Screen PiP Mode**
   - Configured in `AndroidManifest.xml` with `android:supportsPictureInPicture="true"` and full `configChanges`.
   - Single persistent `TextureView`-backed `PlayerView` (`res/layout/exo_texture_player_view.xml`) so transitioning between Expanded, Mini-Player, Fullscreen, and PiP never flashes black or pauses playback.
   - Auto-enters PiP on Home press (`onUserLeaveHint` + Android 12+ `setAutoEnterEnabled` + `setSeamlessResizeEnabled` + `setSourceRectHint`) and via dedicated PiP buttons.
   - Floating PiP `RemoteAction` controls (**Prev**, **Play/Pause**, **Next**).

4. **Mini-Player & Background Audio**
   - Swipe down on the expanded player to shrink smoothly into the floating **Mini-Player Bar** while browsing the app.
   - Continuous background audio powered by Media3 `ExoPlaybackService` (`MediaSessionService`, `foregroundServiceType="mediaPlayback"`, `WAKE_MODE_NETWORK`, AudioFocus, clean unmodified audio output).
   - WebView overrides `onWindowVisibilityChanged` and `document.visibilityState` so background audio continues even when minimized or screen-off.
   - **Black-Screen Audio Mode** (pure `#000000` AMOLED screen) with real-time reactive neon frequency visualizer, clean volume slider, clock, and playback controls.

5. **Extra Features**
   - Separate **Share** (`ACTION_SEND`) and **Copy Link** (`ClipboardManager`) buttons across feed cards, player, history, and WebView bar.
   - **Offline Downloads** with real HTTP Range resumable downloader, progress notifications, pause/resume/delete, and offline ExoPlayer playback for direct media URLs (`MP4`, `WebM`, `MKV`, `M4V`, `MP3`).
   - **In-Place App Update** via GitHub Releases API + `FileProvider` APK installer so updates preserve all Watch History, Downloads, Settings, and Google Sign-In sessions.

## Building Locally

```bash
gradle assembleDebug
# or for release
gradle assembleRelease
```

APK output:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

## Enabling Consistent In-Place Updates on GitHub Actions

Push this repository to GitHub — `.github/workflows/build-apk.yml` automatically builds Debug and Release APKs on every push and creates a GitHub Release when you push a version tag (e.g. `git tag v1.0.1 && git push origin v1.0.1`).

To ensure every future APK installs **in-place** without uninstalling, generate a single release keystore once:

```bash
keytool -genkeypair -v -keystore exo-release.jks -alias exo -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 exo-release.jks
```

Add these 4 repository secrets in **GitHub → Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`: base64 output from above
- `KEYSTORE_PASSWORD`: keystore password
- `KEY_ALIAS`: `exo`
- `KEY_PASSWORD`: key password

Then enter your GitHub repository (`owner/repo`) in **✰ĖӾØ✰ → Settings → In-Place App Update** to check, download, and install updates right inside the app!
