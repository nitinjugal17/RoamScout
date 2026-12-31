# Google Play Store Listing — Roam Scout (v2.0)

## App Name (max 30 chars)
`Roam Scout — Travel & Tolls`

## Short Description (max 80 chars)
`Offline travel guide, automated route tolls, split expenses & trip planner.`

## Full Description (max 4,000 chars)
Roam Scout is your offline-first travel companion for exploring cities, planning multi-day road trips, tracking automated route tolls, and splitting group expenses — all stored privately on your device.

### Always-Visible Obscura Discovery Engine
- Monitor live web extraction across every screen with the persistent Obscura progress bar (menus, review snippets, active host, and cache totals at a glance).
- Discover sights, restaurants, cafés, dietary-friendly dining, and road-trip pit stops (washrooms, fuel/EV, rest areas, medical, parking).
- Sandboxed on-device extraction blocks known ad/tracker domains, isolates cookies, supports non-UTF-8 international sites, and auto-translates foreign menus and reviews.
- Run fast extractive summaries offline or import your own MediaPipe / LiteRT `.task` model for on-device AI digests.

### Automated Route Toll Tracking
- Discover toll booths, gantries, tolled bridges, tunnels, and ferries along your area via OpenStreetMap.
- Live GPS geofence hysteresis and duplicate-guard cooldown automatically add crossed tolls to **Tolls & Fees** expenses with approach warnings and one-tap Undo.
- Scale tariffs by vehicle class (Car, SUV/Van, Motorcycle, Truck/RV, EV/Pass) and inspect corridor cost estimates right inside the Route Toll Tracker.

### Trip Members, Splits, Bulk Edit & Expense Emails
- Add trip members with custom colors, emails, roles, and share weights.
- Split expenses equally, by custom amounts, or payer-only using exact minor-unit rounding (supporting zero-decimal currencies like JPY and KRW).
- Minimize repayments automatically with the built-in N−1 settlement solver.
- Multi-select expenses to **bulk edit** category, trip day, currency (with live conversion), payer, split rule, or tags — or bulk delete atomically.
- Draft and mail rich breakdowns (plain text, XSS-escaped HTML report, and Excel-safe UTF-8 CSV ledger) to the whole group or individual members.

### Offline-First Planning & Trip Stories
- Multi-day itinerary planner with local notifications that survive reboots, app updates, and timezone changes.
- Smart packing lists, offline travel notes, and 5-day weather forecasts.
- Record live Tour Mode routes and render 1080×1920 PNG collages and 720p H.264 MP4 story videos right on your device.
- Adaptive layout for phones, foldables, and tablets in portrait or landscape, with Light, Dark, and System themes.

## Suggested Category & Tags
- **Category:** Travel & Local
- **Content Rating:** Everyone
- **Ads:** Contains no ads
- **In-app purchases:** None

## Release Notes — Version 2.0 (`versionCode 1`)
- New persistent always-visible Obscura progress bar across every screen (including single-place refreshes).
- Automated Route Toll Tracking with geofence hysteresis, vehicle-class tariffs, corridor estimator, and auto-expense logging with Undo.
- Group Trip Members, exact minor-unit expense splitting, simplified settlement transfers, Bulk Edit toolbar, and HTML/CSV/plain-text Email Drafting.
- Security & reliability hardening: Google Maps redirect allowlist, always-on tracker blocking, TLS error handling, non-UTF-8 charset support, reboot/timezone-safe reminders, and non-destructive upgrade migrations.
- Adaptive multi-device UI polish across phones, tablets, foldables, and dark/light themes.

## Recommended Screenshot Set (upload 4–8 phone + tablet shots)
1. Explore screen with coastal hero banner, area digest, and persistent Obscura progress bar
2. Trip Expenses dashboard with category donut, Tolls badge, and Member Balances
3. Route Toll Tracker sheet showing Route Estimate card & Exact/Est. badges
4. Bulk Edit multi-select toolbar & Bulk Edit sheet
5. Draft Expense Email preview with HTML/CSV toggles
6. Obscura Scout Lab live telemetry & sandbox controls
7. Tour Mode live HUD & Trip Story Studio collage/MP4 preview
8. Settings & Model Hub (local MediaPipe LLM, Automated Route Tolls, URL security validation)
