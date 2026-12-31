# Play Console Data Safety Form Guide — Roam Scout

Use these verified answers based on the actual code in `d:\RoamScout`:

## Overview
- **Does your app collect or share any of the required user data types?**
  - **No** developer-side collection or third-party advertising/analytics sharing. All user records stay in local Room SQLite storage on device.
  - Note: Google Play considers certain requests sent to external APIs as "collected" only if transmitted off-device to be stored/processed; disclose conservatively below for reviewer accuracy:
    - **Approximate / Precise Location**: Sent transiently to Overpass/Nominatim/Open-Meteo/Google Maps when the user taps Scan/Weather/Map, purely for **App functionality**. **Not stored by developer, not used for ads, ephemeral.**
    - **Web browsing / App interactions**: User-initiated Obscura extraction loads public venue URLs directly from the user's device. No developer telemetry server receives browsing history.
- **Is all user data encrypted in transit?** **Yes** (`usesCleartextTraffic="false"` in `AndroidManifest.xml`, HTTPS enforced via `network_security_config.xml`; plain HTTP permitted only on loopback `localhost`/`127.0.0.1`/`10.0.2.2`).
- **Do you provide a way for users to request data deletion?** **Yes** — no account/server database exists; users can delete individual items, clear offline cache, clear live data, or uninstall the app inside Settings/Android.
- **Does your app contain ads?** **No**.
- **Does your app use restricted background location (`ACCESS_BACKGROUND_LOCATION`)?** **No**.
- **Does your app use `SCHEDULE_EXACT_ALARM`?** **No** (uses Play-policy-friendly `setAndAllowWhileIdle`).
- **Account creation required?** **No** (fully usable offline with no sign-in).

## Permissions Summary (`AndroidManifest.xml`)
- `INTERNET`, `ACCESS_NETWORK_STATE`
- `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` (foreground only)
- `POST_NOTIFICATIONS` (local itinerary reminders)
- `RECEIVE_BOOT_COMPLETED` (reschedule local itinerary reminders after reboot/timezone change)
