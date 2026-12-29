# ViewTrack (Android)

Native Android GPS fleet tracking application built with Kotlin, Jetpack Compose, Material 3, Room, OkHttp, and osmdroid.

## Features

- **Live Map Tracking**: Real-time Traccar WebSocket + configurable polling telemetry on OpenStreetMap, Google Hybrid/Streets/Satellite, and Esri Satellite Hybrid layers, with rotated vehicle icons, movement tails, and co-location clustering spread.
- **Fleet Management**: Search and filter vehicles by movement status, register new Traccar IMEI devices, assign local driver contacts with quick dial/directions/share actions, and send `engineStop` / `engineResume` commands protected by an optional salted SHA-256 PIN lock.
- **Historical Route Playback**: Scrub and animate recorded Traccar trips or locally cached trails at 1x–10x speed.
- **Reports**: View Today, Yesterday, 7-Day, and 30-Day distance, top/average speed, driving/parked duration summaries, trips, and stops.
- **Geofences & Local Alerts**: Tap-to-place circular geofences on the map with Traccar sync, local enter/exit detection, and local notification history stored in Room.
- **Subscription & Updates**: Account subscription verification (`go.viewtrack.workers.dev`) with AES-GCM encrypted local state and Google Drive release checks (`ViewTrack VTn`).

## Configuration

Set `TRACCAR_DEFAULT_URL` in the Secrets panel (or `.env`) if overriding the default Traccar server URL (`https://demo.traccar.org`).
