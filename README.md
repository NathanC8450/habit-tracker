# Habit app (v0.5)

Android-first, offline-first. Kotlin · Jetpack Compose · Room · WorkManager. A gamified habit app: habits, a strength workout plan, daily quests, a daily word game, check-ins and a reward shop. The spending tracker plugs in later.

**Install:** every push to `main` builds an APK on GitHub Actions and publishes it under [Releases](../../releases).

## The game layer (v0.3)
- **Setup questionnaire:** name, optional body stats (stored on the phone only), goal, push-up count, experience and joints to look after. It sets your starting level on each exercise (flagged joints stay on supported versions), pre-picks habits for your goal, and sets the reminder time. You can redo it from the Me tab.
- **Habits with mental-load tiers:** Light (10 XP, 4 coins), Medium (25 XP, 10 coins), Heavy (50 XP, 20 coins). You pick the tier for each habit.
- **No punishment:** a ×2 comeback bonus after 3+ days off, and a streak bonus of +5% a day, capped at ×1.5. There's no health bar to lose.
- **Daily quests:** 3 a day, always including the workout, with the other 2 rotating. Finish all 3 to open a chest worth 60 XP and 30 coins.
- **Daily word:** a 5-letter word in 6 tries, the same for everyone on a given day. Solving it pays up to 60 XP; just playing still pays a little.
- **Evening check-in:** a mood rating plus "what did you do today", worth 20 XP.
- **Coins and reward shop:** define real-life treats with coin prices and redeem them. Workouts, walks, habits and games all pay coins.
- **Achievements and level-ups:** 22 badges and a confetti celebration for each level-up.
- **Tabs:** Today · Play · Progress · Shop · Me.

## v0.4
- **Arm day bonus session** and an **exercise guide** for every exercise: type, steps, rest between sets, dos and don'ts, plus YouTube and wikiHow search links.
- **Streak freezes:** cost 100 coins, and you can hold up to 2. They're spent automatically on a missed day and bridge the streak without adding to it.
- **Flexible habits:** every day or N days a week, count targets (e.g. 8 glasses, paying out once on completion), and per-habit reminders.
- **Progress tab:** 16-week activity heatmap (frozen days in ice blue), weekly XP bars, mood trend, habit completion over 28 days, and exercise levels with level-up dates and personal bests.
- **Backup & export (Settings):** save the database to any file, restore it (checked first; older backups migrate), and export a zip of CSV files.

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

## v0.5: form check and guidance
- **Live camera form check** (Today → workout → "🎥 Check my form", or Practise from the exercise library). On-device ML Kit pose detection; frames are analysed and discarded, never recorded or uploaded.
  - Counts full and half reps and scores each one out of 100, for box squat, push-ups, close-grip push-ups, curls, hammer curls, overhead press, glute bridge and RDL.
  - Faults: depth/range, lowering too fast, torso lean, hip sag, curl swing and elbow drift, bridge pause, RDL turning into a squat, and **joint lockout** (for hypermobility).
  - Spoken cues, a skeleton overlay, a set summary with the main thing to fix, and reps and score logged straight to the chosen set. The form score is stored per exercise (DB v5).
- **Animated demos** for all 18 exercises: original stick-figure animation from joint angles, at the real tempo, with the working joint highlighted. Tap to pause; still image if animations are turned off on the phone.
- **Swaps:** change an exercise for one workout (missing kit, no space, sore joint).
- **Warm-ups** matched to the session's muscle groups, ticked off as you go.
- **Strength Score** (0–100) per muscle group and overall, with the 30-day change, plus per-exercise form history on Progress.
- New achievements: Clean Set, Form Master, Strength Score 25/50.

