# Privacy Policy — Roam Scout

**Effective Date:** December 31, 2026
**Package / App ID:** `com.aistudio.roamscout.rvkptn`
**Contact:** `[INSERT YOUR SUPPORT EMAIL ADDRESS]`

Roam Scout is an offline-first travel discovery, itinerary planning, road-trip companion, and group expense management app. Your travel data is stored **locally on your device** in an app-private SQLite (Room) database and DataStore preferences. Roam Scout does **not** operate developer-run analytics servers, ad networks, or user accounts.

## 1. Data Stored Locally on Your Device
- Saved places, cached menus, review snippets, and generated summaries
- Trip itineraries, packing lists, travel notes, and reminder schedules
- Trip members (names, optional emails, share weights), expenses, bulk-edit tags, and custom currency rates
- Automated toll checkpoints, crossing logs, and Tour Mode GPS breadcrumbs / stop moments (including photos you explicitly attach)
- Optional imported local LLM model files (`.task`, `.litertlm`, `.bin`)

You can clear cached live discoveries or uninstall the app at any time to delete locally stored data.

## 2. Permissions We Request
- **Location (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`)**: Used only when you request nearby place discovery, pit-stop/toll scanning, or active Tour Mode tracking. You may enable **Approximate location only** in Settings to round coordinates to ~1.1 km. Location is never collected in the background when the app is closed.
- **Notifications (`POST_NOTIFICATIONS`)**: Used solely for local offline itinerary reminders scheduled on your device.
- **Receive Boot Completed (`RECEIVE_BOOT_COMPLETED`)**: Used solely to reschedule your local offline itinerary reminders after a device reboot, app update, or timezone change.
- **Internet & Network State (`INTERNET`, `ACCESS_NETWORK_STATE`)**: Used to fetch public travel data, weather, map embeds, and optionally user-configured endpoints when you are online.

## 3. Third-Party Services & Network Requests
When you actively use online features, your device connects directly to:
- **OpenStreetMap / Overpass API & Nominatim**: Place, pit-stop, toll checkpoint discovery, and geocoding using the area center/radius you pick.
- **Open-Meteo**: 5-day weather forecasts for your selected area coordinates.
- **Wikipedia / Wikivoyage / Wikimedia Commons**: Public travel summaries and landmark thumbnails.
- **Google Maps (Embed & Optional Places API / App Intent)**: Map previews and optional turn-by-turn navigation handoff. Governed by Google's Privacy Policy.
- **Direct Venue Websites & Public Search via Obscura Sandbox**: Extracted inside an isolated on-device WebView with known tracker/ad domains blocked (`doubleclick.net`, `google-analytics.com`, `hotjar.com`, etc.), third-party cookie isolation enabled by default, and HTTPS-only enforcement for remote endpoints.
- **Optional User-Configured Endpoints**: Local/self-hosted Ollama or remote Obscura servers are contacted only if you manually enable and configure them (plain HTTP is restricted to loopback addresses `localhost`, `127.0.0.1`, `10.0.2.2`).

## 4. User-Initiated Sharing & Exports
Email expense drafts (plain text, HTML report, CSV ledger), JSON itinerary exports, packing checklists, travel notes, and rendered trip story collages/MP4 videos are created **locally on your device** and shared only when you tap Share / Open Mail Draft and choose another app.

## 5. Security
- Network traffic enforces TLS/HTTPS (`usesCleartextTraffic="false"`) except loopback HTTP bridges configured by the user.
- Short Google Maps redirect resolution uses an HTTPS + Google-host allowlist to prevent open redirects.
- HTML email reports escape user-supplied text and CSV exports apply formula-injection guards.
- Roam Scout does not sell personal data or integrate third-party advertising SDKs.

## 6. Children's Privacy
Roam Scout is not directed to children under 13 and does not knowingly collect personal information from children.

## 7. Changes to This Policy
Updates will be posted at this URL with a revised effective date.
