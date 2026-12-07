# Net Meter

A small, ad-free Android internet speed meter and data-usage tracker. It replaces apps like *Internet Speed Meter Lite*, and it can import their saved history.

<p>
  <img src="screenshots/home.png" width="320" alt="Net Meter home screen: live speed, then Today, Yesterday, This month, Last 30 days and Lifetime usage cards">
</p>

<img src="screenshots/notification.png" width="480" alt="Net Meter notification with live download/upload speed and today's mobile and Wi-Fi usage">

## Features

- **Live speed in the status bar**: the current speed is drawn as the notification icon and updates every second.
- **Notification**: shows download and upload speed, plus today's mobile and Wi-Fi usage.
- **Usage cards**: Today and Yesterday side by side, This month and Last 30 days side by side, and Lifetime below. Each card shows **Mobile**, **Wi-Fi** and a **Total**, with a bar showing the split.
- **Average per day** on This month, Last 30 days and Lifetime.
- **Import from Internet Speed Meter Lite**: brings over every day the old app recorded, including the years its own screen never shows.
- **Export CSV**: the ↓ button saves `date, mobile_MB, wifi_MB, total_MB` for every day.
- **Starts on boot**, needs no internet permission, and has no ads or analytics. All data stays on the phone, in a local SQLite database.

## How it works

`SpeedService` is a foreground service. Once a second it reads the kernel's traffic counters through `TrafficStats`:

- The change in total bytes gives the live speed.
- The change in mobile bytes counts as **mobile**. Everything else counts as **Wi-Fi** (this includes hotspot and Ethernet).
- Usage is saved to a per-day table every 10 seconds, in MB, the same unit the old app used.

| File | Role |
|---|---|
| `SpeedService.java` | Foreground service, status-bar speed icon, daily accounting |
| `Db.java` | SQLite store, period sums, one-time history import |
| `MainActivity.java` | The dashboard UI (built in code, no XML layouts) |
| `BootReceiver.java` | Restarts the service after reboot or update |
| `tools/extract_ism_backup.py` | Turns an Internet Speed Meter Lite backup into `assets/usage_history.json` |

## Build

There's no Gradle: the build uses only the Android SDK command-line tools.

Requirements:
- Android SDK with `platforms/android-34` and build-tools 36 or newer
- JDK 17 or newer (Android Studio's bundled `jbr` works)

```bash
./build.sh                 # produces NetMeter.apk
adb install -r NetMeter.apk
```

On first build, `build.sh` creates a local signing key, `nm.keystore`. It's in `.gitignore`, so it never gets committed. To use your own key, set `NETMETER_KEYSTORE` and `NETMETER_KS_PASS`.

## Bring over your Internet Speed Meter Lite history

Internet Speed Meter Lite lets Android back up its data, so you can pull its history over USB without root:

```bash
adb backup -f ism.ab -noapk com.internet.speed.meter.lite   # tap "Back up my data" on the phone, no password
python tools/extract_ism_backup.py ism.ab assets/usage_history.json
./build.sh && adb install -r NetMeter.apk
```

Net Meter imports that file once, the first time it runs. `assets/usage_history.json` is in `.gitignore`, so your personal history stays out of the repo.

> `adb backup` is deprecated, but it still works on many devices. It works only if the app allows backups.

## Notes

- Android 8.0 (API 26) or newer is required. Tested on a Galaxy Note 9 running Android 9.
- On Samsung and other phones that stop background apps aggressively, let Net Meter ignore battery optimization. The app asks for this on first launch.
