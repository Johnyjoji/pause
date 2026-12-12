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

The app has five tabs, drawn as small icons along the bottom: **Home** (a house), **Stats** (bars),
**Words** (quote marks), **Music** (notes) and **Settings** (sliders). The open tab is inked in full with a
thick line above it. TalkBack reads each tab's name aloud.

- **Home** is laid out like a front page. The lead says what the guard is doing right now (On duty,
  Resting or Off) and which apps it covers; below it are today's time, check-ins, turned-back count and
  streak, the day hour by hour, and each app's progress toward your daily limit. "In brief" holds three
  rows: preview the stop screen, keep Pause running (its status shows on the row; tap it for the steps),
  and guarded apps. Once you have answered "did you do what you came for?" today, a line under the numbers
  says how many times you got it.
- **Settings** is a list of grouped rows. A row shows its current value; tap it and a small card opens with
  the slider (or the hours and days), with a Done button. Groups: When it stops you, The wait, When you
  finish (the "did you do it?" question), Limits, Guarded apps (each with its own icon in newsprint grey, a
  letter if the app isn't installed) and The timer.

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

## Greeting, tonight's reflection, widget, stop-screen tabs

- **Greeting.** "Good morning" at the top of Home from 4 am until 9 am. The rest of the day, no greeting.
- **Tonight's reflection.** From 9 pm until 4 am, Home and Stats open with the day in a few sentences: time
  (compared with the day before), check-ins, times you kept scrolling, what you got done, your busiest hour,
  your streak, and one line for tomorrow. After midnight it still talks about the day that just ended.
- **Widget.** Long-press the home screen → Widgets → Pause. It shows today's time in your guarded apps,
  your streak, check-ins, and either "did what you came for" or times kept scrolling. Tap it to open Pause.
  It redraws when a number changes and about every half hour; it has no timer of its own.
- **Stop-screen tabs.** Below your task: **Today** (the relevant lines), **Week** (the last 7 days) and
  **Music** (what is playing, with Pause / Play). A tab with nothing to show is left out. The two stats tabs
  follow the "Today on the stop screen" switch; the Music tab appears whenever music is on.

## Today on the stop screen

Under your task, below a hairline, the stop screen can show up to three small lines about today. Pause picks
only the ones that bear on that moment, and shows nothing when none do:

- **Time today.** With a daily limit: "Today: 38 min of 60 min in Instagram" (once there is a minute to show).
  Without one, only when today holds more than this one stretch. Left out when the limit is what stopped you,
  because the top line already says so.
- **Did you do what you came for.** "Got what you came for 2 of 3 times today", once you have answered at
  least once. Not shown on the stop screen that comes before the question screen, since there is no task yet.
- **Keep scrolling.** If you have kept scrolling in this check-in: "You have kept scrolling twice since you
  checked in". If not, and you have a streak of 2 days or more: "Tapping “Keep scrolling” ends your 5-day
  streak". Otherwise, if you kept scrolling earlier today, how many times.

Switch it off in Settings → When it stops you → *Today on the stop screen*. "Preview the stop screen" uses
your real numbers for today, so it may show none.

## Did you do what you came for?

When a check-in ends on purpose, Pause asks one question: **did you do what you came for?**

- **Done on the timer.** A card with your task covers the app: **Yes**, **Not quite** or **Skip**. Any of the
  three sends you home. Back counts as Skip. The clock stops while the card is up.
- **"I'm done" on the stop screen.** The two buttons turn into the same question. Back there still just closes
  the app, no question.
- **Not asked** when you simply leave the app, when the stop screen came before the question screen (daily
  limit already used up, so there was no task), or when you switch it off: Settings → *When you finish* →
  *Ask if I did it*. "Preview the stop screen" shows the question too, but its answer is not kept.

The answers appear on **Stats → Reflection** for Today, 7 days and 30 days: one bold sentence ("You got what
you came for 5 of 7 times in the last 7 days (71%)"), a few plain ones about what stands out (how long the two
kinds of check-in ran, your best and hardest day, a task that keeps coming back as "not quite"), and for 7 and
30 days a column of small squares per day (filled = got it, hollow = not quite). Recent check-ins carry a small
"Got it" / "Not quite" tag, and Home shows today's tally. Only answered check-ins are scored; skipped ones are
mentioned but not counted. The time and task sentences use the last 60 check-ins Pause keeps, so for 30 days
they may cover fewer than the whole month.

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
- **Reflection** – your answers to "did you do what you came for?" (see above).
- **Recent check-ins** – the last eight, with the task, how long, how each one ended, and your answer if you gave one.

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
- It does not read your screen's text. It sees which app is open, window sizes (floating windows) and, only while YouTube is in front with "YouTube: Shorts only" on, the internal names of YouTube's screen parts (see v2.13).
- The question screen and the timer pill are drawn as accessibility overlays, so the "draw over other
  apps" permission isn't needed. The stop screen is an ordinary screen that closes itself the moment you
  leave it.

## Files worth knowing

- `PauseService.kt` – detects Instagram opening, runs the session, shows the screens
- `Views.kt` – the question screen, the timer pill, the "did you do it?" card and the stop screen's layout
- `NudgeActivity.kt` – the full-screen window that holds the stop screen
- `PauseTileService.kt` – the Quick Settings tile that switches the guard off before you pay
- `SongPartsActivity.kt` – choosing which parts of a song to play
- `MusicPlayer.kt` – plays the song (or its parts) while the stop screen is up
- `MainActivity.kt` – the main screen and its five tabs
- `Icons.kt` – the five tab icons, drawn in code (no image files)
- `Charts.kt` – the plain bar chart, the split bar and the day-by-day squares on the Stats tab
- `Prefs.kt` – default quotes and settings

## v2.0 — Warm Modern Editorial redesign

A visual and layout redesign only. Features, settings, counters, timers, preference keys and the
AccessibilityService handling are unchanged.

- Ivory/sage/terracotta palette, sans-serif UI, serif only for quotes; rounded cards and buttons.
- Bottom navigation: Home, Insights (was Stats), Quotes (was Words), Music, Settings — icon plus label.
- Top bar with a status dot and word (On duty / Resting / Off).
- Home: status card, "Today at a glance", "Tonight's reflection" (9 pm–4 am), quick actions.
- Settings groups renamed: Stop screen, The wait, Check-in, Limits and schedule, Guarded apps, Timer pill.
- Restyled question screen, timer pill, stop screen (tabs panel), ask card and home-screen widget.
- Layout follows common app patterns: Settings, Quick actions, Quotes and Music are grouped lists inside rounded cards with small headings above them.

## v2.1 — floating windows and "Rest Pause"

- **Skip floating windows** (Settings → Limits and schedule, on by default): a guarded app in a floating,
  pop-up, split-screen or picture-in-picture window gets no question screen, timer or stop screen. Pause
  compares the window's size with the screen (under about 80% counts as floating) and never looks inside it.
  To get window sizes Android requires the accessibility service to declare `canRetrieveWindowContent`, so
  the permission text on the Accessibility screen is now stronger than before. Pause still does not read
  text, fields or messages.
- **Rest Pause** (Home → Quick actions, and a "Rest Pause" Quick Settings tile): leave guarded apps alone for
  15 minutes, 1 hour, or until you turn it back on. Starting a rest ends any check-in in progress.

## v2.2 — night widget and Pip

- From 9 pm until 4 am the widget shows the day's reflection: time in guarded apps, how it compares with the day
  before, and one line for tomorrow. It still refreshes about every half hour, so the switch can lag a little.
- Pip, an original little robot mascot (eyes shaped like a pause symbol), appears on the widget and on the Home
  status card. Pip is sleepy at night, while resting, and when protection is off.

## v2.3 — music pill and player

- The stop screen's Music tab is replaced by a small pill at the right edge: a spinning record (the song's
  embedded cover if the file has one, otherwise a soft gradient with a note) and three bars that dance while
  the music plays.
- Tap the pill: the quote glides down and shrinks to a caption, and a player opens with the record, the song
  name, a progress line and controls (play/pause, restart, and next part when the song has two or more chosen
  parts). The chevron or Back returns to the quote. The progress line shows where you are; it is not a slider.
- The Today and Week tabs stay.

## v2.4 — the check-in question lives on the stop screen

- Tapping Done on the timer, or "I'm done" on the stop screen, no longer asks "Did you do what you came for?":
  those just end the check-in.
- The stop screen has a **Check-in** tab, shown first when there is a task. It asks the question (Yes / Not quite).
  Once answered, the same tab turns into today's results: what was logged, "N of M times today", and a plot of the
  day's answers on a 24-hour line (filled dot = got it, ring = not quite, this one highlighted).
- The answer is kept with the check-in and counted when it ends, once. Later stop screens in the same check-in
  open straight on the results. The Settings switch "Ask if I did it" turns the tab off.

## v2.6 — stop-screen Today and Week as tiles

- The Today and Week tabs on the stop screen show small tiles (a big number with a short label) instead of
  sentences. Time against your daily limit also gets a thin progress bar.

## v2.8 — music player polish

- While the player is open, "I'm done" and "Keep scrolling" shrink up into the free corner beside the quote caption
  (small buttons with the same actions and the same wait countdown) and grow back when you return.
- The records spin more slowly (the player's about 42 s a turn, the pill's about 24 s).
- Back (the phone's back button or gesture) closes the music player first and returns to the quote; only the next
  Back closes the stop screen.

## v2.9 — a better widget

- Two sizes that switch as you resize: a compact one (time, caption, streak) and a full one (adds three small numbers).
  From about 3 cells tall it also shows an hourly chart (this hour in terracotta) and two buttons: "Rest Pause" /
  "Resume Pause" and "All insights →".
- Taps: the stats and the chart open Insights, anything else opens Home.
- Rest Pause from the widget rests for an hour; the header and Pip show when it is resting.
- It switches to the night reflection at 9 pm and back at 4 am on its own (one quiet alarm, no new permission, Android
  may shift it a little), and updates when a rest ends.
- Pip is sleepy at night and while resting. After a resize, the right layout is chosen from the widget's size.

## v2.10 — more starter quotes

- 19 new starter quotes: quieter, sadder ones about time that does not come back, and a few short lines from films
  (with the film named). Existing users get them added once on first launch; nothing of yours is changed or removed.
  "Add the starter quotes back" in the Quotes tab restores any you deleted.

## v2.13 — YouTube: Shorts only

- New switch (Settings → Limits and schedule, on by default): with YouTube in the guarded apps, Pause runs
  only while a Shorts video is playing. Normal videos get no question screen, timer or stop screen.
- How: Shorts and videos share one YouTube screen, so while YouTube is in front Pause checks about once a
  second for a big full-screen part whose internal name contains "reel" or "shorts". Three misses in a row
  count as "a normal video". Nothing runs when YouTube is not in front. Text is never read.
- Needs the accessibility flag `flagReportViewIds` (permission text on the Accessibility screen updated).
- Untested on a real phone. If YouTube renames its parts in an update, Shorts may stop being noticed.
  Turning the switch off guards all of YouTube again.

## v2.14 — liquid-glass widget with the full hourly chart

- The widget's hourly chart now matches Insights → "When you scroll": thicker bars, and every hour labelled
  (12a, 1, 2 … 11, 12p, 1 … 11), the current hour in the accent colour. It is drawn to fit the widget's width.
- The widget background is a frosted, translucent "glass" pane: tinted see-through fill, bright rim, soft
  highlight on the top edge, faint glow along the bottom; the buttons are glass too. Android widgets cannot
  blur the wallpaper, so the frost is a tint, not a true blur.
