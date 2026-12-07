# Backend: when, and how, on the Pi

**The app doesn't need a backend yet.** Everything is stored in Room on the phone. Add the backend when one of these becomes true:
- you want backups that survive losing the phone,
- you want a second device or a web view,
- the spending tracker needs server-side bank integration.

## Why it will be easy to add
- Every table has a **client-generated UUID** primary key, an **`updatedAt`** (epoch ms) and a **`deletedAt`** soft-delete column.
- All app code talks to the `WorkoutRepository` interface. A `SyncingWorkoutRepository` can wrap `LocalWorkoutRepository` without touching the screens or the domain.

## Suggested shape (Spring Boot 3, Java 21)
```
POST /api/v1/sync
  body:    { deviceId, since: <lastServerTime>, changes: { sessions:[], exerciseLogs:[], levels:[], walks:[], weekPlans:[] } }
  returns: { serverTime, changes: { …rows updated on the server since `since`… } }
```
- Last-write-wins on `updatedAt`, per row. For one user on a couple of devices, that's enough.
- Postgres or SQLite on the Pi. SQLite with WAL mode is fine for one user and keeps the Pi's RAM free for the stock trader.
- Auth: one long random API key per device in a header, plus HTTPS through **Tailscale** (or a Cloudflare Tunnel). Don't port-forward the Pi to the internet.
- On Android, a WorkManager job runs sync on app start and once a night when on Wi-Fi.

## Sharing the Pi with the stock trader
- Run each as its own systemd service (or a container) with a memory cap, e.g. `-Xmx256m` for the habit backend.
- Use a separate database file or schema per app, and separate users and ports.
- Back up the DB nightly to somewhere off the Pi (e.g. rclone to cloud storage).
