# MOVE v1.6.0-dev.1 — Android native GPS test

This is an experimental native build based on the actual v1.5.0-dev.2 HTML, not a replacement for the web PWA. Keep main / GitHub Pages untouched. Android 10+ (API 29+) is required for this test build. No iPhone build is included.

## Build on GitHub (no local Android Studio required)

1. Create `native-gps-development` from `main` in A1SC-CycleLab-Test.
2. Extract this ZIP. Upload the `native-android` folder and `.github/workflows/move-native-test.yml` to the root of the new branch, keeping directory paths. Do NOT replace the root `index.html` or `sw.js` on main. On Mac Finder, Command+Shift+. shows hidden folders. If the browser skips `.github`, create the workflow separately at `.github/workflows/move-native-test.yml` on the same branch, using the supplied YAML content.
3. The push triggers the workflow. Open https://github.com/jjmadridt/A1SC-CycleLab-Test/actions and select the run on `native-gps-development`. If Actions is disabled, enable it for the repository. A failed build must be diagnosed from its log; this workflow has not been executed here.
4. On a successful run, download artifact `MOVE-v1.6.0-dev.1-Android-test`, extract `app-debug.apk`, and install on the Android device. Allow installation from your browser/file manager only for this trusted APK, then disable that permission if desired. The app is named MOVE Native Test. Allow precise location and optionally notifications when first starting; then tap Start once safely stopped. Keep the PWA installed and don't clear its storage.

Alternative on Mac: Open `native-android` in Android Studio, use JDK 17 and Android SDK 35, sync Gradle, then build debug APK. Gradle 8.9 / AGP 8.7.3. For command-line build use installed Gradle 8.9: `gradle :app:assembleDebug` from this folder. No Gradle wrapper is supplied.

## What changed

* Native GPS_PROVIDER location foreground service; requests high-accuracy fixes every second, actual callback timing depends on device/signal. No internet permission or network dependencies for GPS. Partial CPU wake lock during active session. Activity KEEP_SCREEN_ON flag while session active and UI visible. Location session is independent of WebView. Android still controls foreground service scheduling, manual lock, permissions, shutdown/force-stop and power restrictions; recovery after process kill is best effort, not a guarantee.
* App-private SQLite journal stores each delivered location and session state immediately. UI consumes ordered batches and rebuilds the ride from raw samples after reopening; actual gaps are retained. Journal stays until finished ride is saved in native WebView History. Acknowledgement is idempotent at the UI layer, and history save failure keeps journal available. Existing GPS filtering/calculation logic is retained; route limit and accuracy/elevation limitations remain. Raw native sample count and maximum interval between consecutive raw fixes (excluding explicit pause boundaries) are shown for finished rides; raw sample count does not guarantee quality or continuous usable fixes.
* Android and PWA have separate storage: old rides remain in existing PWA, not automatically copied to native app. GPX export is through Android Downloads. Ghost uses bundled outline fallback; remote map scripts and street tiles are intentionally disabled in native test for bridge security. Home opens Train Lab in an external browser. Return to Origin remains a placeholder. The existing branding/layout are reused. Native wake lock is not equivalent to screen-lock recording, which must be tested.
* Debug signing uses bundled, deliberately non-secret TEST ONLY key to support future updates of this same test package. Never use it for production, distribution, or an app store. Future dev builds must retain this key if preserving test app data across installs.

## Field validation (safe, separate short rides)

1. Screen on, normal internet: 5 minutes; confirm auto-start/stop and screen stays lit.
2. Screen on, airplane mode: 5 minutes; leave Android location enabled and wait for initial GPS fix. GNSS cold-start may be slow without assistance.
3. Screen locked, normal internet: 5 minutes, unlock safely, Finish. Compare recorded outline and sample count / largest interval.
4. Screen locked, airplane mode: 5 minutes, same procedure. Change settings only while stopped. Do not interact with device while riding.
5. If successful, 60-minute test against Garmin; compare distance, ride time and route gaps. If interrupted unexpectedly, reopen and verify reconstruction. Do not force-stop the app during a normal ride; OS force-stop is a hard recording stop.

## Local validation

`node test-replay.js` exercises actual UI replay/GPS functions against a mock native journal: 601 historical fixes, multiple batches, reload, missing-fix gap, manual pause, history write failure and duplicate prevention. JS syntax, XML and Java grammar were parsed. This is not a substitute for compilation against Android SDK, emulator or physical field validation. This source package has not been compiled into an APK locally.
