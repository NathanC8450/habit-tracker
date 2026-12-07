# Habit app: workout module (v0.1)

Android-first, offline-first. Kotlin · Jetpack Compose · Room · WorkManager. Workout tracking is the first feature; word games, check-ins and the spending tracker plug in later.

See **[PLAN.md](PLAN.md)** for the training plan this app encodes.

## What it does
- **Tonight card:** tells you whether tonight is a main session or a keeper, and why (planned evening, Wednesday deadline, recovery day, weekend catch-up). It also has a "Rough night? Do a keeper instead" escape hatch.
- **Session logging:** warm-up, then each exercise at your current level, with targets pre-filled (last time + 1 rep), knee/joint cues, an effort rating and a joint-pain tick.
- **Auto-progression:** level up when every set tops the range without grinding; joint pain steps you down. Only main sessions drive progression; keepers just keep the streak alive.
- **Gamification:** XP (main 100, keeper 30, walk 10), a day streak and a week streak, a **×2 comeback bonus** after 3+ days off (no punishment for missed days), and a streak bonus up to ×1.5.
- **Dog walk:** one-tap daily tick.
- **Week planner:** pick 2 main evenings. On Sundays it switches to planning next week.
- **Evening reminder (19:30, changeable in Settings):** on Sunday it prompts you to plan next week; on other days it nudges you towards a main session or a keeper. It stays quiet once you've trained.
- **Backfill:** log a session for Today, Yesterday or any day in the last 14 days (for paper notes). XP for a backfilled session only uses history before that date.
- **History:** every session with its sets. You can edit reps, effort or joint pain, or delete a session. Levels are then **recomputed by replaying the whole log in date order**, so edits, deletes and backfills can never leave a level wrong. Past dog walks can be ticked here too.
- **Rest timer:** tap ⏱ Rest after a set (90 s for main sessions, 45 s for keepers), with +15 s / Skip and a beep at the end.
- **Home-screen widget:** shows tonight's job (main / keeper / done) and your day and week streaks. Tap it to open the app.

## Layout
```
app/src/main/java/com/nathancameron/habit/
  domain/workout/   Program (exercises, ladders, sessions), Progression, WeekRules, LevelReplay   ← pure Kotlin
  domain/game/      Gamification (XP, streaks, levels)                               ← pure Kotlin
  domain/WorkoutService.kt   app logic on top of the repository                       ← pure Kotlin
  data/             WorkoutRepository (the seam for future sync) + Room implementation
  ui/               Compose: home, session, history, settings screens, theme
  reminders/        WorkManager evening reminder (time from the settings table)
  widget/           TonightWidget (AppWidgetProvider + RemoteViews, no Glance)
```

## Run it
1. Open the folder in Android Studio (Ladybug or newer) and let it sync. It may offer to bump the library versions in `gradle/libs.versions.toml`; that's fine.
2. Run on your phone (minSdk 26).
3. Tests: `./gradlew test`. The domain and service tests (52) don't need a device.
4. Long-press the home screen → Widgets → Habit to add the Tonight widget.

Database is at **version 2** with a written migration from v1 (adds `session_log.createdAt` and the `settings` table), so an install of v0.1 upgrades in place.

## Backend
Not needed yet. See [docs/BACKEND-ON-THE-PI.md](docs/BACKEND-ON-THE-PI.md) for when to add it and how to run it alongside the stock trader on the Pi.

## Next ideas
- Per-exercise progress chart (level and reps over time).
- Swap an exercise for an alternative (e.g. if the split squat bothers a knee).
- Widget colour per tonight's kind; a "tick walk" button on the widget.
- Room migration test (`MigrationTestHelper`) once the v1/v2 schema JSONs are exported by a first build.
- Sync to the Pi backend (see docs).
