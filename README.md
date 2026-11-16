# Pause — a breath before the scroll

Every time you open Instagram, Pause covers it with one question: **what are you here for?**
Type a task ("find a movie", "reply to Aarav"), tap Start, and a small pill with your task and a
timer floats at the top. **Drag the pill anywhere** (say, away from Instagram's search bar) and Pause
remembers the spot; "Put the timer back at the top" in Timing resets it. When the time you allowed is up, a full-screen **stop-scrolling screen**
appears with **one of your own quotes set huge in the middle of the page** (it shows first, then your
task, the quiet word "breathe" and the buttons fade in) and **your chosen music**.

The stop screen is a full screen of its own, not a layer on top of Instagram. That covers Instagram
completely, so Android stops it and the reel pauses while your music plays. "Keep scrolling" closes the
stop screen and Instagram is right where you left it.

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

## If it only works while the Pause app is open

The guard is an Android Accessibility service, so it doesn't need the Pause app open. On many phones,
though, the maker's "cleaner" force-stops an app when you swipe it out of Recents or when auto-start is
off. Do these once (the **Keep Pause running** card in the app opens the right screens for your brand):

1. **Battery:** set Pause to *No restrictions / Unrestricted*.
2. **Auto-start / background activity:** switch it on for Pause. On Xiaomi / Redmi / POCO this is the one
   that matters most: Settings → Apps → Manage apps → Pause → Autostart.
3. **Lock Pause in Recents:** open Recents, long-press the Pause card (menu icon on some phones) and lock it.
4. **Test:** swipe Pause away, open Instagram. The question screen should still appear.

If Android switches the guard off anyway, the card at the top of the app says so the next time you open it.
Turn the guard back on there.

## If Instagram still plays under the stop screen

Some phones (Xiaomi / Redmi / POCO especially) don't let an app open a full screen from the background
unless you allow it. When that happens Pause falls back to a plain screen drawn over Instagram, which
cannot pause the reel, and a red note appears near the bottom of the app. Fix it once:

1. Open **Settings → Apps → Manage apps → Pause → Other permissions** (the red note's button goes there).
2. Allow **Display pop-up windows while running in the background**. On some phones also allow
   **Show on lock screen**.
3. Tap **Preview the stop screen**. If the red note goes away and Instagram is not behind it, it works.

## If Google Pay says your phone has an unsafe app

Google Pay (and some banking apps) refuse to run when they find an app they can't vouch for. Pause is
installed from outside the Play Store and runs as an **Accessibility** service, the permission that
banking malware abuses, so it can trip that check even though Pause cannot read your screen and has no
internet permission. Google doesn't publish the exact rule, so this is the most likely cause, not a
certainty. You do not need to uninstall:

1. **Before paying**, switch the guard off. Fastest: add the **Pause** tile to Quick Settings (swipe
   down, tap the pencil / "Edit", drag **Pause** in), then tap it. Or tap **Paying with Google Pay?
   Switch the guard off first** at the top of the Pause app. Or Settings → Accessibility → Pause → Off.
2. **Pay.**
3. **Afterwards**, tap the tile again (it opens the Accessibility screen) and switch Pause back on.
   Android doesn't let an app switch an Accessibility service on by itself.

## Customise (all inside the app)

The app has five plain-text tabs along the bottom: **Home** (guard on/off, today's three numbers, the
stop-screen preview and the keep-running steps), **Stats**, **Words**, **Music** and **Settings** (timing and
guarded apps).

- **Your words** – add or delete quotes. They show on the question screen and the stop screen.
- **Your songs** – add as many songs as you like from your phone (select several at once). Tap the
  ♪ line under any quote to give it its own song, the built-in calm loop, or "Shuffle my songs".
  When the stop screen appears, a quote is picked and its song plays with it.
- **Parts of a song** – under each song, tap "Whole song · choose parts". Set where a part starts and
  ends with the two sliders (or the −1s / +1s nudges), tap Play to hear it, then "Add this part". Add as
  many parts as you want: they play one after another with a short fade between them, then start over.
  With no parts chosen, the whole song plays.
- **Timing** – first nudge after N min, repeat every N min, how long you can leave and return to
  the same task, an optional 8-second wait before "Keep scrolling", and "Wait longer each time I keep
  scrolling" (below).
- **Daily limit** – how many minutes you allow yourself in each guarded app per day (off by default).
- **Guard hours** – only guard at certain hours and on certain days (off by default).
- **Guarded apps** – Instagram by default; YouTube, Facebook, Snapchat, X and Reddit are optional.

## Daily limit, guard hours, growing wait, streak

- **Daily limit.** Each guarded app has its own count of today's time (screen on, inside the app; the
  question screen and the stop screen don't count). When it reaches your limit: if you are checked in,
  the stop screen comes up at that moment and says the day's minutes are used up; if you open the app
  after that, the stop screen comes **first**, before the question. "Keep scrolling" there takes you to
  the question screen. Once the limit is used up, "Keep scrolling" is held for at least 10 seconds, and
  the stop screen returns on your normal repeat interval. Resets at midnight.
- **Guard hours.** Switch on "Only guard at certain times", set From / Until and tap the days. From later
  than Until runs past midnight (10 pm to 6 am is the night), and the small hours belong to the evening
  they started on, so "Mon–Fri nights" includes Saturday 1 am. From equal to Until means the whole day.
  Outside the hours Instagram just opens, and the word at the top of the app says **Resting**. A
  check-in that is already running is not cut off when the hours end.
- **Growing wait.** Each time you tap "Keep scrolling" within one check-in, the next stop screen makes you
  wait 6 seconds longer before the button works: 8, 14, 20, 26 … up to 45 seconds. A new check-in starts
  again at the base wait.
- **Streak.** On Stats: days in a row without tapping "Keep scrolling", and your best run. Days you never
  opened a guarded app count as clean, and the run is counted from the first day Pause has numbers for
  (about four months at most). Today counts until you tap "Keep scrolling".

## What the numbers on the Stats tab mean

Every outcome has its own counter, so nothing is counted twice.

- **Time in your guarded apps** – only time spent inside them with the screen on. The question screen and
  the stop screen don't count. Compared with yesterday (Today), or the 7 / 30 days before.
- **Check-ins** – you typed a task and tapped Start.
- **Turned back** – you tapped "Never mind" on the question screen. No check-in happened.
- **How check-ins ended** – you tapped Done on the pill, you closed it at the stop screen, or you just left
  the app (the grace time ran out).
- **Stop screen shown / closed / kept scrolling** – the preview button is never counted. A stop screen that
  came before the question (daily limit already used up) isn't a check-in, so it's counted only as
  "Stopped by your daily limit".
- **Through the day / When you scroll** – minutes per hour, so you can see which hours get you.
- **Recent check-ins** – the last eight, with the task, how long, and how each one ended.

Older versions counted "Never mind", "Close it" and "Done" together as "closed early", which is why that
number could be bigger than the check-ins. It can't be split afterwards, so check-ins and time from before
are kept and the old "closed early" number is dropped. Numbers older than about four months are cleared.

## If you pull down the notification shade

Android sends no signal when the shade closes and Instagram is simply in front again, so Pause can't be
told you never left. When a window Pause doesn't recognise takes the screen, it takes the pill down (you
may really have left) and then waits for up to your "Same task if I come back within" time. A tap or
scroll inside Instagram in that time shows you're still there: the pill comes back and the timer carries
on, without counting the time spent in the shade. It is not instant: the pill returns on your first tap
or scroll in Instagram. If it still doesn't come back, the grey line on Home names the window that
Pause mistook for leaving. Tell me what it says.

## Why it's light on battery

- It uses one Accessibility event type ("a window changed"). The one exception is the short wait
  described above: for at most the "same task" time after an unclear window, it also hears taps and
  scrolls, only to see whether they happen in Instagram, then stops. No text events, ever.
- No background loop, no foreground notification, no wakelocks, no network, no libraries.
- Screen off or Instagram closed = nothing scheduled at all.
- It cannot read your screen (`canRetrieveWindowContent` is off). It only sees which app is open.
- The question screen and the timer pill are drawn as accessibility overlays, so the "draw over other
  apps" permission isn't needed. The stop screen is an ordinary screen that closes itself the moment you
  leave it.

## Files worth knowing

- `PauseService.kt` – detects Instagram opening, runs the session, shows the screens
- `Views.kt` – the question screen, the timer pill and the stop screen's layout
- `NudgeActivity.kt` – the full-screen window that holds the stop screen
- `PauseTileService.kt` – the Quick Settings tile that switches the guard off before you pay
- `SongPartsActivity.kt` – choosing which parts of a song to play
- `MusicPlayer.kt` – plays the song (or its parts) while the stop screen is up
- `MainActivity.kt` – the main screen and its five tabs
- `Charts.kt` – the plain bar chart and the split bar on the Stats tab
- `Prefs.kt` – default quotes and settings
