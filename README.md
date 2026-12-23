# Family Hub TV

Minimal Android TV / Google TV / Fire TV fullscreen WebView wrapper for the **Family Hub** `/kiosk` dashboard.

## Features
- **Fullscreen kiosk display** with immersive system bars and `FLAG_KEEP_SCREEN_ON` so the TV stays awake.
- **Persistent cookies & `localStorage`**: your HMAC Kiosk PIN cookie and per-device theme survive TV restarts.
- **Leanback + standard launcher support**: installs cleanly on Android TV, Google TV, Fire TV, and wall-mounted Android tablets.
- **Host-locked navigation**: keeps links inside your configured Family Hub HTTPS origin.
- **Remote control menu**: press **Menu** (or **long-press Back**) to Reload, jump to `/kiosk/unlock`, change the kiosk URL, or clear cache.
- **Offline/error overlay**: D-pad focusable **Retry** and **Change URL** buttons if Wi-Fi drops.

## Quick Setup
1. Open `/home/antigravity/family-hub-tv` in **Android Studio** (JDK 17, Android SDK 35).
2. Update `DEFAULT_KIOSK_URL` in `app/build.gradle.kts` if your deployed URL differs from `https://home.coryevansmith.com/kiosk`.
3. Build the APK:
   ```bash
   ./gradlew assembleDebug
   ```
   (Or use **Build → Build Bundle(s) / APK(s) → Build APK(s)** in Android Studio.)

## Sideloading onto Android TV / Google TV / Fire TV
1. Enable **Developer Options** and **USB / Network Debugging** on your TV.
2. Connect and install via `adb`:
   ```bash
   adb connect <TV_IP_ADDRESS>:5555
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Launch **Family Hub** from the TV app row.
4. On first launch, you'll be redirected to `/kiosk/unlock` — enter your **Kiosk PIN** once. The read-only cookie persists across restarts.

## Tips
- Press **Menu** or **hold Back** on the remote to open the quick settings menu anytime.
- Pair this with **PR #23** in `family-hub` so your TV's chosen theme won't be overwritten by stale server settings.
