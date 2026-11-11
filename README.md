# Pause — a breath before the scroll

Every time you open Instagram, Pause covers it with one question: **what are you here for?**
Type a task ("find a movie", "reply to Aarav"), tap Start, and a small pill with your task and a
timer floats at the top. When the time you allowed is up, a full-screen **stop-scrolling screen**
appears with your task, a breathing orb, one of **your own quotes**, and **your chosen music**. The
reel underneath is paused while it plays.

## Build the APK (free, ~5 minutes, no installs)

1. Unzip this folder. Make a free GitHub account and create a new empty repository.
2. In the repo click **Add file → Upload files** and drag in **everything inside the unzipped
   `Pause` folder**, including the hidden `.github` folder (turn on "show hidden files" if you can't
   see it). Commit.
3. Open the repo's **Actions** tab → **Build APK** → **Run workflow** (it also runs on every push).
4. When it turns green (a few minutes), open the run and download **Pause-apk** from *Artifacts*.
   Unzip it to get `app-debug.apk`.

Prefer Android Studio? Open the `Pause` folder, wait for Gradle sync, then
**Build → Build APK(s)**.

## Install and switch it on

1. Copy `app-debug.apk` to your phone and open it (allow "install unknown apps" if asked).
2. Open **Pause** → **Turn the guard on** → find **Pause** in the Accessibility list → switch it on.
3. If the switch is greyed out ("Restricted setting"): tap the underlined help text in Pause →
   **⋮ menu → Allow restricted settings**, then go back and try again. Android does this for any app
   installed outside the Play Store.
4. Tap **Preview the stop-scrolling screen** to see it, then open Instagram.

**Xiaomi / Oppo / Vivo / Realme / Samsung:** these phones sometimes stop background services. Lock Pause
in the recents screen and set its battery mode to *No restrictions* / *Autostart on*.

## Customise (all inside the app)

- **Your words** – add or delete quotes. They show on the question screen and the stop screen.
- **Soft landing music** – pick any song from your phone, or use the built-in calm loop.
- **Timing** – first nudge after N min, repeat every N min, how long you can leave and return to
  the same task, and an optional 8-second wait before "Keep scrolling".
- **Guarded apps** – Instagram by default; YouTube, Facebook, Snapchat, X and Reddit are optional.

## Why it's light on battery

- It uses one Accessibility event type ("a window changed"). No scroll, tap or text events.
- No background loop, no foreground notification, no wakelocks, no network, no libraries.
- Screen off or Instagram closed = nothing scheduled at all.
- It cannot read your screen (`canRetrieveWindowContent` is off). It only sees which app is open.
- Screens are drawn as accessibility overlays, so the "draw over other apps" permission isn't needed.

## Files worth knowing

- `PauseService.kt` – detects Instagram opening, runs the session, shows the screens
- `Views.kt` – the question screen, the timer pill and the stop screen
- `MainActivity.kt` – the settings screen
- `Prefs.kt` – default quotes and settings
