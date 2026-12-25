# Game Turbo+

[日本語](README.md) | **English**

An Android app for HUAWEI phones. Pull the bar at the edge of the screen to get a column of apps and a set of meters. Apps open as popup windows on top of your game.

> Unofficial. Not affiliated with Huawei.

[Download (APK)](https://github.com/Connectan/GameTurboPlus/releases/latest)

## Features
- **Open apps as popups**: wide, 3:2, square, 3:4, tall or automatic, with adjustable size
- **Editable app column**: choose and reorder the apps
- **Meters**: CPU, FPS, temperature, battery
- **eco / Turbo+**: eco turns on the phone's power saving only while gaming (needs the setup below). Turbo+ is the normal state without power saving; it does not raise performance
- **Bar**: always shown or only while gaming, on the left or right. It is translucent outside games
- **Notch avoidance** in landscape
- Quick Settings tile; Japanese, English and Simplified Chinese

## Usage
1. Install and open the app, then allow "Display over other apps"
2. Pull the bar at the edge of the screen
3. Tap Edit to choose apps

### To use eco
Grant this once from a computer, and again after reinstalling the app.

```bash
adb shell pm grant com.connectan.gameturboplus android.permission.WRITE_SECURE_SETTINGS
```

## Limitations
- Android 11 or later. Popups use a HUAWEI-only window mode and do not work on other brands
- Only tried on one phone, a Mate 50 Pro (HarmonyOS 4.2)
- "Gaming" mostly means the screen is in landscape, so landscape video counts too
- FPS is the screen's refresh count and can differ from the game's own frame rate
- CPU is the current clock relative to the maximum clock, not utilization

## Build
`./build.sh` (Android SDK 35 and JDK 17; no Gradle). A signing key is generated on the first run.
