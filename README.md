<div align="center">

# Launcher

**Nine-slot home screen launcher with T9 app search, notification filtering, and a glanceable status strip.**

[![CI](https://github.com/crowleysimon/launcher/actions/workflows/ci.yml/badge.svg)](https://github.com/crowleysimon/launcher/actions/workflows/ci.yml)
![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84?logo=android&logoColor=white)
![Kotlin · Jetpack Compose](https://img.shields.io/badge/Kotlin_%C2%B7_Jetpack_Compose-7F52FF?logo=kotlin&logoColor=white)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

</div>

<p align="center"><img src="docs/screenshots/home-dark.png" width="240" alt="Launcher 9-slot home screen grid with live alarm status chip over dimmed wallpaper in dark theme" />&nbsp;&nbsp;<img src="docs/screenshots/all-apps-light.png" width="240" alt="Launcher All apps screen with T9 digit search and slot numbers in light theme" /></p>

On a phone with keys `1` through `9` right under your thumb, a 3×3 home grid turns launching your daily apps into muscle memory. Launcher pairs nine instant number slots with a live status pill for Weather, Clock, and Notes, T9 search across every installed app, and quiet notification filtering — completely navigable by keypad while keeping touch responsive when you reach for the screen.

## Highlights

- **Nine home slots** — 3×3 grid where `1`–`9` launch assigned apps (or pick an app for an empty slot) and focus lands on the first filled slot on open.
- **Glanceable status strip** — observes read-only status providers from sibling [Weather](https://github.com/crowleysimon/weather), [Clock](https://github.com/crowleysimon/clock), and [Notes](https://github.com/crowleysimon/notes) apps above the home grid.
- **All apps** — searchable installed-app catalogue with T9 digit search, `1`–`9` row shortcuts, and per-app actions (assign to slot, hide, filter notifications, App info, uninstall, rename).
- **Notification filtering & log** — when Notification Access is granted in system settings, automatically dismisses notifications from filtered apps and stores a local log (`0` from Home).
- **Settings** — default-home prompt, hidden apps, notification filter, notification log, hint-bar style (following shared Panel preferences unless overridden locally, with `*` **Follow family** reset), and wallpaper dim.

## Keypad controls

| Context | Key | Action |
|---|---|---|
| Home grid | Directions / OK | Move focus / launch slot (or assign empty slot) |
| Home grid | `1`–`9` | Launch slot `1`–`9` directly |
| Home grid | `0` | Open filtered-notification log |
| Home grid | Call | Open phone dialer |
| Home grid | `*` | Home menu for focused slot (or Settings on empty slot) |
| Home grid | `#` | Open All apps |
| All apps / Settings | `1`–`9` / OK | Activate numbered row / confirm selection |

## Privacy & permissions

- **No accounts, no analytics, no tracking, and no outbound network requests of its own.** Nothing about installed apps or filtered notifications leaves the device.
- **Backup policy.** `android:allowBackup="true"` is enabled deliberately so Android backs up launcher preferences (slot assignments, hidden and filtered app sets, custom labels, wallpaper dim, and appearance overrides), while `backup_rules.xml` and `data_extraction_rules.xml` exclude `notification_log.preferences_pb` from both cloud backup and device transfer so notification text never leaves the device.
- **Permissions.** `app/src/main/AndroidManifest.xml` declares `REQUEST_DELETE_PACKAGES` (for the system uninstall dialog), the opt-in family status `READ_STATUS` signature permission, and `<queries>` for launchable apps and sibling status providers; Notification Access is a system special grant (`BIND_NOTIFICATION_LISTENER_SERVICE`). No `INTERNET` permission is declared by Launcher, though `sentry-android` merges `INTERNET` into the final APK manifest for optional release crash reporting.
- **Optional release crash reporting.** Release builds support optional Sentry crash, ANR, and app-start reporting configured via gitignored `local.properties` (`sentry.dsn`), disabled by default when left empty (and skipped in debug builds; auto-session tracking and bytecode tracing instrumentation are disabled).

- **Family provider authorization.** Launcher requests the signature-level `com.crowleysimon.family.permission.READ_STATUS` permission. A provider opts into that exact shared contract by declaring the permission and setting `android:readPermission`; Launcher does not assume another provider uses it or intercept provider-to-provider traffic. Clock remains unchanged by this integration; Weather, Clock and Notes stay on the existing read-only query path.

## Catalogue identity & failure handling

- Pins and routes persist `AppKey`: profile serial + package + activity (+ shortcut ID), with legacy package-only pins migrating deterministically to the current user's matching activity. Custom labels, hidden apps, and notification filters remain package-global by explicit product policy.
- `LauncherApps` enumerates every launcher activity in enabled profiles and bounded static/dynamic/pinned shortcuts (16 per package, 96 per profile). It also performs profile-correct activity/shortcut launches and loads activity/shortcut icons. Activity labels retain distinct entry points; no primary-activity collapsing policy is hidden in the sort.
- Catalogue state is explicitly Loading, SuccessEmpty, SuccessNonEmpty, ErrorWithCache, or ErrorNoCache. Package/profile/resume triggers conflate and stale query/provider completions are discarded. Retry is on Home/All Apps; initial failures cannot open the empty-slot picker.

## Building from source

Requires JDK 21 and Android SDK (`minSdk` 34, `compileSdk` 37.1, `targetSdk` 37).

Clone [`crowleysimon/family-ui`](https://github.com/crowleysimon/family-ui) next to this repository (`../family-ui`), or pass `-PfamilyUiDir=/path/to/family-ui` / set `FAMILY_UI_DIR`:

```sh
git clone https://github.com/crowleysimon/family-ui.git
git clone https://github.com/crowleysimon/launcher.git
cd launcher
```

Create a gitignored `local.properties` with `sdk.dir=/path/to/Android/Sdk` if `ANDROID_HOME` is not set. To enable release APK signing, copy `keystore.properties.example` to `keystore.properties` (gitignored) and point it at your keystore; without `keystore.properties`, release builds fall back to the debug signing config.

Run Android Lint and Robolectric unit tests as **separate** Gradle invocations (co-running K2 FIR lint analysis with test sources can intermittently crash):

```sh
./gradlew :app:lintDebug --console=plain
./gradlew :app:testDebugUnitTest --console=plain
./gradlew :app:assembleDebug --console=plain
./gradlew :benchmark:assemble --console=plain
```

Baseline and startup profiles are stored under `app/src/main/generated/baselineProfiles/` and exercised via `:benchmark`.

### Project layout

```text
app/src/main/java/com/crowleysimon/launcher/
├── LauncherApplication.kt    Application entry point and release-only Sentry init
├── MainActivity.kt           Single activity, key dispatch, and intent handling
├── apps/                     Installed app repository, package receiver, T9 matching, icon loader
├── data/                     In-app licence inventory (Licenses.kt)
├── di/                       Hilt modules
├── notifications/            NotificationListenerService, filter rules, and local log store
├── settings/                 DataStore settings store and shared FamilyPreferences bridge
├── status/                   Sibling status provider observer & formatter (Weather, Clock, Notes)
└── ui/                       LauncherRoot, Navigator/AppController, components, theme, and screens
benchmark/                    Macrobenchmark and baseline profile generator
```

## Part of the keypad suite

Built for compact Android keypad phones (such as the Doov R77 Pro and Qin F25) — touch still works when you want it, but every screen is designed to be 100% usable with the physical keypad alone. All twelve apps share [`family-ui`](https://github.com/crowleysimon/family-ui):

- [Browser](https://github.com/crowleysimon/browser) — WebView browser with host ad-blocking & reader mode
- [Clock](https://github.com/crowleysimon/clock) — Alarms, timers, and stopwatch
- [Contacts](https://github.com/crowleysimon/contacts) — System address book with T9 search
- [Files](https://github.com/crowleysimon/files) — Local file manager and document picker
- [Gallery](https://github.com/crowleysimon/gallery) — Local photo and video gallery
- [Games](https://github.com/crowleysimon/games) — Offline keypad games shelf (Sudoku, 2048)
- [Launcher](https://github.com/crowleysimon/launcher) — 9-slot home screen launcher
- [Notes](https://github.com/crowleysimon/notes) — Voice-first local notes and checklists
- [Panel](https://github.com/crowleysimon/panel) — Notification & quick-settings panel
- [Podcasts](https://github.com/crowleysimon/podcasts) — Offline-capable podcast player
- [RSS](https://github.com/crowleysimon/rss) — Local RSS/Atom feed reader
- [Weather](https://github.com/crowleysimon/weather) — Local-first forecasts and radar

## License

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for the full text.

- [CONTRIBUTING.md](CONTRIBUTING.md)
- [SECURITY.md](SECURITY.md)
- [THIRD_PARTY.md](THIRD_PARTY.md)
