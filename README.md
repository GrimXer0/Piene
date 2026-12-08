# Piene

**Your controls, under your thumb.**

[![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Latest Release](https://img.shields.io/github/v/release/GrimXer0/Piene)](https://github.com/GrimXer0/Piene/releases/latest)

Piene is a fast, deeply customizable radial pie menu for Android designed for effortless one-handed navigation and control. Swipe in from the left or right screen edge to access navigation actions, apps, shortcuts, live media controls, and radial sliders—rendered directly via Android's Accessibility overlay without requiring the "Display over other apps" permission.

---

## Features

### Radial Pie Menu & Custom Rings
- **Flexible Slices**: Configure up to 7 primary slices with built-in actions, live modules, custom rings, apps, or launcher shortcuts.
- **Secondary Hold Actions**: Assign an optional press-and-hold action to any slice for double the utility.
- **Nested & Outer Rings**: Group related controls into custom sub-rings (up to 7 items each) and optionally pin an always-accessible outer ring.
- **Flick-to-Select**: Fast gesture recognition with optional center tooltips and adjustable hold delay.

### Built-in Actions & Live Modules
- **60+ Built-in Actions** across Navigation, Device, Media, Text, Quick-Open Settings, and Developer categories.
- **Interactive Modules**:
  - **Now Playing**: Live album artwork, playback controls, and a wavy or straight seek bar.
  - **Calendar**: View upcoming events for the day or jump straight to creating a new event.
  - **Recent Apps**: Swipe back to recently used apps instantly.
  - **Current App**: Quick access to App Info, Force Stop, and controls for the foreground app.
  - **Modes**: Switch Android / Pixel Modes (via Shevery).
- **Radial Sliders**: Place up to 3 curved sliders (top, middle, bottom) for **Brightness**, **Media Volume**, **Ring Volume**, **Alarm Volume**, **Flashlight**, or **Media Seek**, with optional tap-to-set.

### Visual & Tactile Customization
- **Pie Themes**: Choose between **Expressive** and **Solid** styles with independent tuning for hole size, slice gap, corner radius, icon size, shadows, bevels, and background dim.
- **Material 3 Expressive Theming**: Supports dynamic Wallpaper & Style colors (`SPEC_2025`), curated seed palettes, and Light / Dark / System modes.
- **8 Motion Styles**: *Fan*, *Ripple*, *Cascade*, *Flip*, *Gather*, *Sweep*, *Scale*, and *Fade*, with adjustable animation speed.
- **Center Display**: Show a live Clock, Date, Battery status, or keep it minimal.
- **Haptics & Sound**: Configurable haptic intensity (*Light*, *Medium*, *Strong*) and optional UI sound profiles (*Tile*, *Pebble*, *Glass*, *Keys*, *Wood*, *Soft*, and more).

### Edge Handles & Smart Behavior
- **Customizable Handles**: Enable left, right, or both edges with independent sizing and vertical placement, 8 handle shapes (*Pill*, *Thread*, *Glow*, *Beads*, *Drop*, *Moon*, *Tab*, *Aurora*), custom colors, visibility opacity, and automatic keyboard avoidance.
- **Context-Aware Auto-Pause**: Automatically pause Piene in games, video apps, landscape orientation, on the lock screen, or in user-selected excluded apps.
- **Quick Settings Tile & Boot Start**: Pause/resume anytime from the Quick Settings shade, and automatically restore handles after reboot.
- **Practice Mode, Backup & Updates**: Includes an interactive gesture practice screen, JSON configuration export/import, and a built-in updater powered by GitHub Releases.

### Optional Privileged Actions (Shevery)
Piene integrates with **[Shevery](https://github.com/HmnDev-Tech/Shevery-API)** (a modernized Shizuku privilege API) to unlock system-level actions without root, including:
- Direct toggles for Wi-Fi, Bluetooth, Mobile Data, Dark Theme, Battery Saver, Location, Auto-Rotate, Night Light, Extra Dim, Color Inversion, and Grayscale.
- Hardware/navigation helpers (Forward, Menu/Search/Enter keys, Page Up/Down, Scroll to Top/Bottom, Close App, Force Stop, Clear Recents).
- Developer toggles (Layout Bounds, GPU Overdraw, Refresh Rate, Demo Mode, Wireless Debugging, Animation Speed) and Reboot options.

---

## Installation

1. Download the latest release APK from the [GitHub Releases](https://github.com/GrimXer0/Piene/releases/latest) page.
2. Install the APK on your Android 10+ device.
3. Open **Piene** and enable the **Piene Controls** Accessibility Service when prompted.

---

## Permissions

Piene only requests permissions needed for the features you choose to use:

| Permission / Service | Purpose |
| --- | --- |
| **Accessibility Service** *(Required)* | Renders edge handles & pie overlay, performs global navigation actions (Back, Home, Recents, Screenshot, Lock Screen), and detects foreground apps for auto-pause. |
| **Notification Listener** *(Optional)* | Powers the **Now Playing** module (media metadata, artwork, playback controls, and seek bar). |
| **Modify System Settings** *(Optional)* | Adjusts screen brightness, adaptive brightness, and screen timeout. |
| **Do Not Disturb Access** *(Optional)* | Toggles Do Not Disturb and sound modes. |
| **Calendar / Usage Access** *(Optional)* | Powers the **Calendar** and **Recent Apps** modules. |
| **Battery Optimization Exemption** *(Recommended)* | Prevents the OS from stopping the overlay service in the background. |
| **Shevery Privileged API** *(Optional)* | Unlocks privileged toggles, developer options, and shell-backed actions. |
| **Internet & Install Packages** *(Optional)* | Checks GitHub Releases and installs in-app updates. |

---

## Building from Source

### Prerequisites
- **JDK 17** or newer
- **Android SDK** with `compileSdk = 36` (minimum supported Android version: API 29 / Android 10)
- Gradle 8.11.1 (included via `./gradlew`)

### Build Commands

```bash
# Clone the repository
git clone https://github.com/GrimXer0/Piene.git
cd Piene

# Build a debug APK
./gradlew assembleDebug

# Build a release APK
./gradlew assembleRelease
```

The output APK will be located in `app/build/outputs/apk/`.

### Release Signing (Optional)
Release builds look for signing credentials in `keystore.properties` at the repository root (or via environment variables `PIENE_STORE_FILE`, `PIENE_STORE_PASSWORD`, `PIENE_KEY_ALIAS`, `PIENE_KEY_PASSWORD`). If not provided, the build falls back to the debug keystore.

```properties
storeFile=keystore/piene-release.jks
storePassword=your-store-password
keyAlias=piene
keyPassword=your-key-password
```

---

## Project Structure

```text
app/src/main/java/com/piene/app/
├── data/        # DataStore-backed configuration repository & JSON backup/restore
├── engine/      # Action execution, app/shortcut queries, module data, Shevery bridge, GitHub updater
├── model/       # Serializable config models (slices, rings, sliders, themes, handles, settings)
├── overlay/     # Edge handle view, radial pie geometry, custom canvas icons & overlay renderer
├── service/     # Accessibility service, Notification listener, Quick Settings tile, Boot receiver
└── ui/          # Jetpack Compose screens, M3 Expressive theme, color picker & live pie preview
```

---

## Tech Stack

- **Language**: Kotlin 2.1
- **UI**: Jetpack Compose & Material 3 Expressive (`material-kolor`)
- **Persistence**: AndroidX DataStore Preferences & `kotlinx.serialization`
- **Concurrency**: Kotlin Coroutines & StateFlow
- **Privileged API**: Shevery API & LSPosed `hiddenapibypass`

---

> [!NOTE]
> This app was developed with the assistance of AI for writing and iterating on the code.
