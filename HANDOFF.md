# Housekeeper Mini — Agent Handoff

## Project Overview
- **Repo / Folder:** `/Users/Morad/C3PO/Housekeeper-Mini`
- **GitHub:** `https://github.com/aghamorad/Housekeeper-Mini`
- **Targets:** Android phones/tablets AND Meta Quest (Horizon OS / Android 8.0+, API 26–35). Zero Google Play Services; adaptive `NavigationBar` (phone) / `NavigationRail` (Quest/tablet).
- **Design Rules:**
  - **75-Year-Old Rule:** Plain language, big touch/pointer targets, zero jargon, 1-tap actions.
  - **"Made by Morad"** in the Home header, NavigationRail, and About/Updates card.
  - **Self-Updater + Obtainium-style GitHub App Updater:** Checks GitHub Releases for `aghamorad/Housekeeper-Mini` and any user-added `owner/repo` APK releases.

## Current State (2026-12-21) — `v0.5.0` (`versionCode = 8`)
- **Full Surfshark Route Sweep (`engine/SurfsharkSweepEngine.kt`, `assets/surfshark_clusters.json`, `model/HousekeeperModels.kt`, `ui/HousekeeperViewModel.kt`, `ui/Screens.kt`, `SurfsharkSweepEngineTest.kt`):**
  - Bundled all `178` compact Surfshark clusters (`25,877` bytes; no keys/metadata bloat) derived from `RouteSweep/Resources/surfshark_clusters.json`, with optional live refresh from `https://api.surfshark.com/v4/server/clusters/all` cached in app `filesDir`.
  - Added pure-Kotlin JSON parser (works in JVM unit tests without Robolectric/Android `org.json` stubs), region presets (`Nearby`, `Europe`, `Asia`, `All`), port modes (`443 TLS` for Dausos/WireGuard/TLS fallback, `1443 OVPN` with `443` fallback), 3-sample concurrent bounded (8-thread) cancellable TCP probes measuring median latency, jitter, packet loss, and verdict (`Excellent` / `Good` / `Usable` / `Poor` / `Blocked`), ranked live best-first.
  - Kept **zero-scroll** `Routes` tab (`PagerBar` pagination, `>= 48.dp` touch targets, no `LazyColumn`/`verticalScroll`/`horizontalScroll`), moving `Optional LAN Host`, `Run Quick Connectivity Check`, and `Refresh Server List` into an `Options` dialog. Tapping any server copies its hostname to clipboard.
  - Verified: `script/check_harness.py` (`0` failures), `check_mobile_compliance.py` (`0 FAIL, 1 WARN` for `targetSdk=35`), and `JAVA_HOME=/opt/homebrew/opt/openjdk@17 ANDROID_HOME="/Volumes/SANDISK-MO/AI Work/Projects/Genius - Iranian Edition/Android/sdk" ./gradlew testDebugUnitTest assembleDebug --no-daemon` (`BUILD SUCCESSFUL`, **`17/17` JUnit tests PASS**; debug APK built at `app/build/outputs/apk/debug/app-debug.apk`).
  - *Not yet tested on live Android/Quest hardware or cellular carriers.* Release APK/tag not cut yet (push-only per standing rule).

## Previous State (2026-12-17) — `v0.4.3` (`versionCode = 7`)
- **Offline Device Checkup (`ui/DeviceReview.kt`, `ui/Screens.kt`, `DeviceReviewTest.kt`):**
  - Added expandable **Check my device** card inside `OverviewScreen` summarizing storage headroom (`>= 10%` vs `< 10%`), broad file / usage permission status with a direct **Review permissions** shortcut, flagged permission count, and optional external GGUF model suggestion (`Qwen2.5-1.5B-Instruct` or `Qwen2.5-0.5B-Instruct`) with a safe browser link.
  - Added unit tests in `DeviceReviewTest.kt` and bumped `versionName = "0.4.3"` (`versionCode = 7`), triggering `.github/workflows/release-apk.yml` on tag `v0.4.3`.

## Previous State (2026-11-29) — `v0.4.2` (`versionCode = 6`)
- Propagated all applicable **Housekeeper 0.38.7** improvements to Android & Meta Quest:
  - **AI Junk Section + Model Weight Protection (`StorageScannerEngine.kt`, `HousekeeperModels.kt`, `StorageScannerEngineTest.kt`):** Detects aborted local AI model downloads & temp fragments (`*.incomplete`, `*-partial*`, `*.part`, `*.tmp`, `*.download`, `*.lock`) under `StorageCategory.AI_JUNK` and includes them in 1-tap **Select Safe**, while strictly protecting finished local AI weights (`.gguf`, `.safetensors`, `.onnx`, `.tflite`, `.mlmodel`, `.ckpt`, `.npz`) so Large Files / Old Downloads never touch downloaded models.
  - **Purgeable & Cached Storage Card (`StorageScreen`, `StorageScannerEngine.openSystemStorageManager`):** Shows live free space, aggregated app caches, and a 1-tap **Open Android Storage Manager** button (with Meta Quest / Android TV fallback intents).
  - **Detected VPN Clients Row (`NetworkAndUpdateEngine.detectInstalledVpnClients`, `NetworkScreen`):** Automatically detects installed **Surfshark**, **Windscribe**, **ExpressVPN**, and **AmneziaVPN** packages with their live version names while keeping direct non-destructive Surfshark cluster probes intact.
  - Preserves trademark rich maroon/oxblood Dark & warm parchment Light Material 3 theme (`10–28dp` rounded shapes), full Cloudflare Clean VPN studio, Speed Test, Obtainium-style APK updater, and `"Made by Morad"`.

## Previous State (2026-11-28) — `v0.4.1` (`versionCode = 5`) / `v0.4.0` (`versionCode = 4`)
- Built and verified `v0.4.0` (`versionCode = 4`) aligned with macOS **Housekeeper 0.37.0**:
  - **Sleek Obsidian-Glass & Ruby-Oxblood Palette + Rounded Shapes (`Theme.kt`):** Replaced flat dark brown surfaces (`#260C10`/`#331D21`) with sleek obsidian-neutral dark ground (`#121114`), frosted dark surfaces (`#1E1C22`), alabaster light ground (`#F6F5F7`), vibrant ruby-oxblood jewel accents (`#F27266`/`#B2262A`), and generous Material 3 rounded corners (`14dp`/`20dp`/`24dp`/`28dp`).
  - **Direct Non-Destructive Surfshark Server Reachability (`NetworkAndUpdateEngine.kt`):** Route Sweep now directly probes nearby Surfshark clusters (Turkey, UAE, Germany, Netherlands on TCP `443`/`1443` with 2.2s hard timeout) alongside Cloudflare, Google, GitHub, and custom LAN host — never disturbing the active VPN.
  - **Cleaner App Uninstaller (`Screens.kt`):** Streamlined app cards with high-contrast filled crimson **Uninstall** buttons.

## Previous State (2026-11-27)
- Built and verified `v0.3.0` (`versionCode = 3`) with JDK 17 (`JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home ./gradlew testDebugUnitTest assembleRelease`):
  - Release APK: `app/build/outputs/apk/release/app-release.apk`
  - Added **Cloudflare Clean VPN** (`CloudflareVpnEngine.kt`, `NetworkScreen`, `HousekeeperViewModel.kt`, `CloudflareVpnEngineTest.kt`):
    1. **AmneziaWG WARP (Free, zero account / zero Worker abuse-flag risk):** Pure Kotlin RFC 7748 X25519 keypair generator, live Cloudflare WARP registration (`api.cloudflareclient.com/v0a4005/reg`), Light/Heavy junk packets, curated WARP endpoints, 1-tap Copy & Android Share Sheet to AmneziaVPN.
    2. **Cloudflare API Token & Clean IP Scanner:** Guided 3-step token setup, token verification + account/workers discovery + 1-tap Delete Worker, concurrent Cloudflare IPv4 TLS latency scanner, `vless://` link builder with Clean IP as address and Worker/Pages host as SNI/Host, and 1-tap Copy/Share to v2rayNG / Hiddify / MahsaNG.
  - All prior `v0.2.0` features preserved (Signature Burgundy theme, Liquid Glass octopus icon, Speed Test, Storage/Apps/Privacy, Obtainium-style GitHub APK updater).

## Previous State (2026-11-20)
- Built and verified `v0.2.0` (`versionCode = 2`):
  - `./gradlew testDebugUnitTest assembleRelease` passed (`BUILD SUCCESSFUL`).
  - Release APK: `app/build/outputs/apk/release/app-release.apk`
- Features & Updates in `v0.2.0` (aligned with macOS **Housekeeper 0.30.1**):
  1. **Signature Burgundy Theme (`Theme.kt`):** Warm oxblood/burgundy Dark Mode (`#260C10` background, `#331D21` surface, `#EAB19E` accent, `#97393A` primary container) and warm parchment-burgundy Light Mode (`#F9F4F1` background, `#FFFCFA` surface, `#9E2F27` primary).
  2. **Liquid Glass Octopus Icon & In-App Mascot:** Generated multi-density `ic_launcher.png` / `ic_launcher_round.png` (`mdpi`–`xxxhdpi`), `drawable-nodpi/mascot_octopus.png`, and pearlescent Liquid Glass adaptive icon (`ic_launcher_bg.xml` + `ic_launcher_fg.xml`) directly from macOS Housekeeper's canonical Liquid Glass icon and `mascot.png`; added interactive octopus mascot in `OverviewScreen` and `NavigationRail`.
  3. **Zero-Idle-Drain UI Magic:** Event-driven `AnimatedContent` tab transitions, spring-animated RAM & Storage progress bars, tap-bounce octopus mascot, and an event-driven `SpeedArcGauge` in `NetworkScreen` (zero background timers).
  4. **Built-In Live Speed Test (`NetworkAndUpdateEngine.kt`, `Screens.kt`):** Live Cloudflare Edge streaming Download (Mbps), Upload (Mbps), 5-sample median Ping & Jitter (ms), sweeping burgundy arc gauge, and plain-English connection quality verdict.
  5. **Home, Storage, Apps, Privacy & Self-Updater:** All core phone & Meta Quest maintenance screens and Obtainium-style GitHub APK updater preserved.
