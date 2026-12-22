# Soft Power

A soft power button for your tablet: shut down or restart with one tap.
Built and tested on an Amazon Fire tablet, but it works on any Android
device (Android 6.0+).

<p align="center">
  <b>SHUT DOWN</b> &nbsp;·&nbsp; <b>RESTART</b>
</p>

---

## Why three different mechanisms?

Android deliberately gives normal apps almost no power over the device
state. There is **no public shutdown API at all**, and restart is only
available to privileged apps. Soft Power therefore tries every legitimate
route, in order, and falls back gracefully:

| Route | Shutdown | Restart | Setup needed |
|---|---|---|---|
| **Accessibility service** | ✅ via power-menu automation | ✅ via power-menu automation | Enable in Settings → Accessibility |
| **Root** (`su`) | ✅ `reboot -p` | ✅ `reboot` | Rooted device (Magisk, KernelSU, …) |
| **Device Owner** | ❌ (no API) | ✅ `DevicePolicyManager.reboot()` | One-time ADB command |

### How the accessibility route works

With the Soft Power accessibility service enabled, tapping **SHUT DOWN**:

1. Calls `performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)` to open the
   system power menu.
2. Inspects the menu's accessibility tree and clicks **Power off**
   (or **Restart** for the restart button).
3. Confirms the follow-up dialog if one appears.

Safety properties:

- The service is completely inert unless a button was pressed in the app.
- It only acts within a short time window (~15 s) after the request.
- It never reads, stores or transmits screen content.

---

## Install

### Option A: download the APK

Copy `SoftPower.apk` to the device (or host it on a local web page),
open it from the Files app and allow "Install unknown apps" when asked.

### Option B: ADB

```bash
adb install -r SoftPower.apk
```

---

## Setup

### Accessibility (recommended, no root)

1. Open Soft Power.
2. Tap a button → **Open accessibility settings**.
3. Settings → Accessibility → **Soft Power** → enable it and confirm.
4. If the toggle is greyed out ("restricted setting"), first allow it:
   App info → ⋮ → **Allow restricted settings** (Android 11+ sideloads).

### Root (optional)

Install Magisk/KernelSU and grant root to Soft Power when prompted.
Shutdown then works directly via `su -c reboot -p`.

### Device Owner (optional, restart only)

On a device without accounts set up, over USB debugging
(package id stays `dev.wajira.reboot` for update compatibility):

```bash
adb shell dpm set-device-owner dev.wajira.reboot/.AdminReceiver
```

---

## Build from source

Requirements:

- JDK 17
- Android SDK with `platforms;android-34` and `build-tools;34.0.0`
- `zip`

Set the SDK location and build:

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh
```

The signed APK is written to `build/SoftPower.apk` (debug keystore,
generated on first build).

---

## Project structure

```
AndroidManifest.xml                    # app, accessibility service, device admin
src/dev/wajira/reboot/
  MainActivity.java                    # UI + shutdown/restart orchestration
  PowerAccessService.java              # accessibility-based power-menu automation
  AdminReceiver.java                   # device admin, for Device Owner mode
res/
  xml/accessibility_service.xml        # accessibility service configuration
  xml/device_admin.xml                 # device admin policies
  drawable/ic_launcher.xml             # vector launcher icon
  values/strings.xml
build.sh                               # SDK-based build (aapt2 → javac → d8 → apksigner)
```

## Limitations

- A normal app can never power off the device without root or the
  accessibility workaround; this is an Android platform restriction.
- Accessibility automation depends on the power menu's labels
  (English "Power off" / "Restart" / "Reboot").

## Disclaimer

Not affiliated with Amazon. Fire OS is a trademark of Amazon.com, Inc.
