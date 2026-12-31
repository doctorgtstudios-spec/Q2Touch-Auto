# Q2Touch Auto

An experimental Android/Meta Quest companion app for checking whether a Quest headset is ready for the Q2Touch controller-pairing workflow.

## Current scope

The first build is a **read-only diagnostics prototype**. It does not patch, replace, mount, or restart Quest system libraries or services.

It checks:
- Whether the app can obtain a root shell (if the device already grants one).
- Whether the expected sensors HAL process name appears in the process list.
- Android device and ABI information.

## Why the patching step is not included yet

Replacing `/odm/lib64/libtrackingengines.so` is a high-risk system modification. A wrong binary or mount operation can break tracking or prevent normal startup. The patcher must first be independently understood and tested against a matching stock library, with a verified restore path. The Windows executable is not itself an Android patcher.

## Build

Open this repository in Android Studio, or run the included GitHub Actions workflow. The app uses a standard Android Gradle build.

## Safety

Use only on a device you own and have permission to modify. Keep a known-good stock image/backup and a recovery route before attempting any system-level modification.
