# Guruji AI Connector — WinGo 30 Seconds

Permission-based Android screen OCR prototype for reading visible result history.

## Build APK
1. Open this repository in Android Studio with JDK 17 and Android SDK 35.
2. Let Gradle sync, then run **Build > Build APK(s)**.
3. Or open GitHub **Actions** and run **Build Guruji AI Connector APK** using **Run workflow**.
4. Download the **Guruji-AI-Connector-debug** artifact from the completed workflow.

## Use
1. Install the debug APK.
2. Tap **Start Screen Capture** and approve Android's own screen-capture permission prompt.
3. Switch to the WinGo screen. OCR reads visible text and shows it in the app.
4. If OCR is unavailable, enter historical digits manually and tap **Analyze History**.

## Privacy and limitations
- The app reads visible screen content only after the user's explicit Android permission.
- It does not access private APIs, automate login, place bets, or bypass site/app protections.
- OCR can misread animated or small text; verify every extracted result.
- Frequency counts describe past entries only. Random game outcomes cannot be reliably predicted or guaranteed.
- Test on the target Android device before relying on the app.
