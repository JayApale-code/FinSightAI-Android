# FinSight AI — Android App

Lightweight Android application shell for **FinSight AI** (`FinSight-AI` web platform), built with Java, Material 3, and Android `WebView`.

## Features

- Full-screen responsive `WebView` with JavaScript and `localStorage` (`domStorageEnabled`) support for JWT authentication, theme persistence, and Gemini AI chat state.
- Native `AlertDialog` handling for JavaScript `alert()` and `confirm()` prompts.
- Android Back button / gesture navigation through page history (`webView.goBack()`).
- Cold-start loading & server wake-up indicator plus an offline retry overlay.
- Adaptive emerald chart launcher icon.

## Configuration

Set your live backend/web URL in [`app/src/main/res/values/strings.xml`](app/src/main/res/values/strings.xml):

```xml
<string name="finsight_web_url">https://your-app.onrender.com/login.html</string>
```

## Build & Run

1. Open this folder in **Android Studio**.
2. Let Gradle sync (uses Gradle `9.6.0` / AGP `9.5.3` / `compileSdk = 37`).
3. Click **Run** or build a debug APK from PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

The output APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
