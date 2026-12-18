# Sony Square Seat Watcher — Android

Native Android monitor for Avengers: Doomsday at Sony Square, Mirpur.

- Checks public Star Cineplex movie, venue, hall and show inventory.
- Reads per-seat live status from GET /inventory/api/shows/{showId}/availability.
- Shows seat label, row, category and price when the API provides/matches it; also hall, time and format.
- Runs as a foreground service at a 60-second default interval.
- Android notifications plus optional Telegram alerts for newly available seats after the first baseline scan.
- Stores notification credentials in private app preferences.
- Read-only only: no seat locking, ticket booking, checkout, or payment.
- If the public API returns 401/403, the scan is reported as unavailable; no login or challenge bypass is attempted.

Install APK from the GitHub Actions artifact. On phone, allow notifications, optionally enter Telegram bot token/chat ID, tap START MONITORING, and set battery usage to Unrestricted for best reliability.

Build: JDK 17, Android SDK 35, Gradle 8.9; output app/build/outputs/apk/debug/app-debug.apk.
