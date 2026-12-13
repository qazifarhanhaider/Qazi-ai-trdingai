# Smart Chart AI Agent

Smart Chart AI Agent is a native Kotlin + Jetpack Compose Android application that provides an educational, floating AI chart-reading assistant over browsers (such as Chrome) and trading apps.

## Core Architecture

- **Floating Overlay Service (`FloatingAssistantService`)**: Renders a compact, draggable Jetpack Compose orb and analysis result window over other apps via `SYSTEM_ALERT_WINDOW` and a visible Android foreground service notification. Hides the overlay before every live capture so the orb or result window never contaminates the screenshot.
- **On-Demand Screen Capture (`ScreenCaptureController`)**: Uses Android `MediaProjection` + `VirtualDisplay` + `ImageReader` to capture **only a fresh single frame** upon explicit user tap, validating frame timestamps to reject stale or blank frames and respecting `FLAG_SECURE` protected windows.
- **Strict Chart Detection & Validation (`ChartDetector`, `AnalysisValidator`)**: Inspects the screenshot for real candlestick morphology (candle bodies, wicks, chart boundaries, and price progression) before running analysis. Non-chart screens, normal websites, dashboards, or trading lobbies without candles immediately return **NO TRADING CHART DETECTED** (`INSUFFICIENT DATA`).
- **Free Vision Engine (`ChartVisionAnalyzer`, `OnDeviceChartAnalyzer`)**: Uses free-tier Firebase AI Logic (`gemini-3.5-flash-lite` -> `gemini-4-hydrogen` -> `gemini-3.8-flash`) with automatic free on-device fallback (2D candlestick computer vision + Google ML Kit OCR).
- **Local Privacy & Persistence**: Stores analysis text history locally via Room (`AppDatabase`) and preferences via DataStore (`SettingsRepository`). Captured screen bitmaps are recycled immediately after inference and never saved to disk.

## APK & AAB Build Instructions

Use the AI Studio **Settings** menu to generate and download signed APK or Google Play `.aab` packages, or build locally with Gradle:

1. Ensure Android SDK (compileSdk 36 / JDK 11+) and `app/google-services.json` are configured.
2. Build a debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
3. Build a debug or release App Bundle (`.aab`):
   ```bash
   ./gradlew :app:bundleDebug
   ./gradlew :app:bundleRelease
   ```
   Output AAB: `app/build/outputs/bundle/release/app-release.aab`
4. Run local unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest --tests "com.example.ExampleUnitTest" --tests "com.example.ChartDetectionPipelineTest"
   ```
