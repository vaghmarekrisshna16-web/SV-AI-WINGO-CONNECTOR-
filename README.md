# Guruji AI Connector — WinGo 30 Seconds

Android Studio source project for a permission-based screen OCR prototype.

## Build
1. Open this folder in Android Studio (JDK 17, Android SDK 35).
2. Let Gradle sync.
3. Build > Build APK(s), or run `gradle assembleDebug`.
4. GitHub Actions workflow `.github/workflows/build-apk.yml` can build a debug APK; download its artifact.

## Use
1. Install the debug APK.
2. Open Guruji AI Connector and tap **Start Screen Capture**.
3. Approve Android's screen-capture prompt.
4. Switch to WinGo. The service reads visible screen text and returns OCR text to the app.
5. If OCR is unavailable, type historical digits in Manual Result History and tap Analyze History.

## Important limitations
- This prototype reads visible text only. It does not connect to WinGo's private API, log in for you, place bets, or bypass app/site protections.
- Android displays a screen-capture permission prompt; capture can be stopped from the app or system controls.
- OCR output needs validation because page layouts, animations, and overlays can cause reading errors.
- The analysis counts historical digits and colour/big-small categories. It does **not** predict or guarantee the next outcome. Random game outcomes cannot be reliably inferred from a short history.
- Before public release, test on the target Android version and review privacy, foreground-service, and notification requirements.
