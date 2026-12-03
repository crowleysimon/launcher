# Security policy

## Supported versions

Fixes are applied to the `main` branch. There are no maintained release branches.

## Reporting a vulnerability

Please report security issues privately through GitHub's
[security advisories](../../security/advisories/new) for this repository rather than
opening a public issue. Include the app version, device and Android version, and steps
to reproduce.

## Scope

Launcher has no accounts, no analytics, no tracking, and no outbound network requests
of its own (`android:usesCleartextTraffic="false"`).
`app/src/main/AndroidManifest.xml` declares only `REQUEST_DELETE_PACKAGES` (plus
`<queries>` for launchable apps and sibling status providers) and declares no
`INTERNET` permission, though `sentry-android` merges `INTERNET` into the final APK
manifest.

Areas worth scrutinising include:

- **Backup & notification-log isolation (`backup_rules.xml`,
  `data_extraction_rules.xml`)**: `android:allowBackup="true"` intentionally preserves
  launcher preferences, while `notification_log.preferences_pb` is excluded from both
  cloud backup and device transfer so filtered notification text stays on the device.
- **Notification listener (`FilteredNotificationListenerService`)**: non-exported
  service gated by `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`, bound by
  Android only while the user holds Notification Access in system settings.
- **App visibility & status queries (`PackageManagerSource`,
  `GlanceStatusRepository`)**: uses `<queries>` scoped to `MAIN`/`LAUNCHER` activities
  and sibling `weather`/`clock`/`notes` status `ContentProvider` authorities instead of
  `QUERY_ALL_PACKAGES`.
- **Optional release crash reporting (`sentry-android-gradle`)**: release builds only
  (skipped when `FLAG_DEBUGGABLE` is set), crash/ANR/app-start timing only
  (`isEnableAutoSessionTracking = false`, bytecode tracing instrumentation and auto
  installations disabled). `sentry.dsn` and mapping upload credentials (`sentry.org`,
  `sentry.authToken`) are read from gitignored `local.properties` or Gradle properties
  and never committed; an empty `sentry.dsn` leaves Sentry disabled.
