# Google Play Store Publishing Checklist — Roam Scout

## 1. Prerequisites Only You Can Provide
1. **Google Play Console Developer Account** (`https://play.google.com/console`) with an app created for package `com.aistudio.roamscout.rvkptn` (or update `applicationId` if publishing under a different package name).
2. **Real Upload Keystore** (never commit to Git and do **not** store inside `d:\RoamScout`):
   ```powershell
   keytool -genkeypair -v `
     -keystore "$env:USERPROFILE\keystores\roamscout-upload.jks" `
     -alias upload `
     -keyalg RSA -keysize 2048 -validity 10000
   ```
   Back up this `.jks` file and its passwords securely!
3. **(Recommended) Restricted Google Maps API Key**: create `d:\RoamScout\.env` (git-ignored) with:
   ```
   MAPS_API_KEY=AIza...
   ```
   Restrict the key in Google Cloud Console by Android package name + Play App Signing SHA-1. (Without it, Roam Scout still works using embedded Google Maps WebView + Overpass/Nominatim/Wikipedia.)
4. **Hosted Privacy Policy URL**: host `store_listing/PRIVACY_POLICY.md` (after filling in your support email) on GitHub Pages or your website.

## 2. Build the Signed Release App Bundle (`.aab`)
Run from `d:\RoamScout` in PowerShell:
```powershell
$env:KEYSTORE_PATH = "$env:USERPROFILE\keystores\roamscout-upload.jks"
$env:STORE_PASSWORD = "<your-store-password>"
$env:KEY_PASSWORD = "<your-key-password>"

gradle --no-daemon :app:bundleRelease
```
Output bundle:
`d:\RoamScout\app\build\outputs\bundle\release\app-release.aab`

*(Do **not** modify `signingConfigs` in `app/build.gradle.kts` — it already reads `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` with alias `upload`.)*

## 3. Upload & Submit in Google Play Console
1. **App Content**:
   - Paste hosted **Privacy Policy URL**.
   - Complete **Ads** = No ads, **App access** = All features available without login.
   - Complete **Content rating** (Travel & Local / Everyone).
   - Complete **Data safety** using `DATA_SAFETY_GUIDE.md`.
   - Select **Target audience** (13+ or 18+ recommended if not designed for kids).
2. **Store Listing**:
   - Copy text from `PLAY_STORE_LISTING.md`.
   - Upload 512×512 app icon, 1024×500 feature graphic, and phone/7-inch/10-inch tablet screenshots.
3. **Testing → Closed Testing / Production**:
   - Note: New personal Play Console accounts require a 14-day closed test with 12+ opted-in testers before Production access.
   - Upload `app-release.aab` (Google Play App Signing enabled by default).
   - Paste Release Notes from `PLAY_STORE_LISTING.md`, review warnings, and roll out!

## 4. Subsequent Updates
- Increment `versionCode` (e.g., `1` → `2`) and `versionName` in `app/build.gradle.kts` before every new upload.
- Keep your `roamscout-upload.jks` consistent across updates.
