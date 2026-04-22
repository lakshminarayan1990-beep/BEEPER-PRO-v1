# Beeper Pro — Android App

A background alarm app that works with screen off, using AlarmManager + ForegroundService.

---

## How to Build the APK

### Step 1 — Install Android Studio
Download from: https://developer.android.com/studio
Install it (free). Takes about 5–10 minutes.

### Step 2 — Open the Project
1. Open Android Studio
2. Click "Open" (not "New Project")
3. Navigate to the BeeperPro folder and select it
4. Wait for Gradle sync to finish (first time takes 2–5 min, it downloads dependencies)

### Step 3 — Build the APK
1. In the top menu: **Build → Build Bundle(s) / APK(s) → Build APK(s)**
2. Wait ~1 minute
3. A popup says "APK(s) generated" — click **"locate"**
4. The APK is at: `app/build/outputs/apk/debug/app-debug.apk`

### Step 4 — Install on Your Phone
**Option A — USB cable:**
1. Enable Developer Options on phone: Settings → About Phone → tap "Build Number" 7 times
2. Enable USB Debugging in Developer Options
3. Plug in USB, trust the computer on your phone
4. In Android Studio click the ▶ Run button — it installs directly

**Option B — Copy the APK file:**
1. Copy `app-debug.apk` to your phone (via USB, Google Drive, email, etc.)
2. On your phone: Settings → Install Unknown Apps → allow your file manager
3. Tap the APK file to install

---

## Important Android Settings After Install

For the alarm to fire reliably with screen off:

1. **Battery Optimization — DISABLE it for Beeper Pro:**
   Settings → Battery → Battery Optimization → find Beeper Pro → select "Don't optimize"

2. **Allow background activity:**
   Settings → Apps → Beeper Pro → Battery → "Unrestricted"

3. **Exact Alarms (Android 12+):**
   If prompted, allow "Schedule exact alarms" permission

These steps are critical. Without them, Android may kill the service.

---

## How It Works (Technical)

- Uses **AlarmManager.setExactAndAllowWhileIdle()** — this fires even in Doze mode with screen off
- **ForegroundService** keeps the app alive and shows a persistent notification
- **PARTIAL_WAKE_LOCK** wakes the CPU for the duration of each beep
- **ToneGenerator on STREAM_ALARM** plays loud alarm sound that bypasses silent mode
- All session state passed via Intent extras, so nothing is lost between alarm firings
