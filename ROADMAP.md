# Ramzi roadmap — recorded requests

Order is set by main and recorded below. Each item is recorded as asked, with the scope the request
itself sets.

## Standing refusal

**WiFi password cracking / guessing / recovery: refused, permanently out of scope.**
He asked for it directly. It is not built, it will not be built, and any future request that sounds
like it goes back to main instead of being reinterpreted. Nothing in the app touches stored network
credentials, `/data/misc/wifi`, WPS, handshakes or deauth.

## Order set by main (he left the choice to main)

1. **Private search**, built inside batch 2's search so papers and memory are covered when they arrive.
2. **Prayer-shaped time** (see below), moved ahead of hidden chats, radar and profile.
3. **Hidden chats** plus the app lock (lock is part of the feature, not optional).
4. **Radar**, after reminders and papers are actually wired.
5. **Profile**, after memory.

If any of it slips, tell main instead of quietly reordering.

### App lock rules (from main)
- Platform biometric or device credential, not a homemade PIN. A code is the fallback.
- Never store anything that could be used to recover it (verifier only, no reset path).
- If he forgets it, the hidden chats stay hidden and the app says so; no reset that defeats it.
- Copy says it protects against someone glancing at the phone. It never implies it survives a forensic exam.

## Prayer-shaped time (only these three behaviours)

The assistant's sense of time is prayer-shaped, decided in one place, not spread across ten features.
1. A long task: it names the next prayer and how long is left, and offers to start now or wait.
   "فاضل نص ساعة على العصر، أعملها دلوقتي ولا بعدين؟"
2. Gaps in the day between prayers, not between clock hours: "فاضلك ٤٠ دقيقة بين العصر والمغرب".
3. Adhan due while it is working on something long: it stops and says so instead of talking over it.
Report the edges when built: before fajr, after isha, and next prayer a few minutes away.

## Additions awaiting his pick

### A. Radar screen (the app's own watchlist)
One place showing everything the app is currently watching on his behalf: a price, a deadline, a reply
he is waiting for, a paper that is due, a news item.
- It is a **view** over watches and reminders that already exist, not a fifth store. No new table.
- Readable at a glance: what it is, what it is waiting for, when it last checked, when it next checks.
- Nothing appears on it that the app is not actually tracking; a watch that is off does not show.
- Belongs after the reminders batch (5) and the papers batch (3) exist, since it renders their rows.

### B. Private on-device search
Everything he owns, messages, papers, notes, memory, searched on the phone, nothing leaving it.
- Extends batch 2's search (which covers chats) to papers and memory facts.
- Local index only: SQLite FTS over the app's own tables. **No model, no network, no provider call**
  on the search path. If a result is opened and he then asks a question about it, that is the normal
  chat path, separate from the search itself.
- Arabic normalisation already decided for chat search (hamza forms, taa marbuta, alef maqsura,
  diacritics, tatweel) applies to the same index.

### C. Hidden conversations
A chat he can mark hidden: it leaves the list and normal search, and does not open without the
gesture or code he set.
- Threat model stated honestly in the UI: protects against someone glancing at the phone. It does not
  claim to defeat a forensic examination, and the copy must not imply that it does.
- The chat's messages stay in the same database, flagged hidden. Not encrypted-at-rest theatre; the
  honest line is what the copy says, not a fake padlock.
- Hidden chats are excluded from search unless he has unlocked hidden chats in that session.
- Needs the app-lock gesture/code piece, which does not exist yet.

### D. A profile of him, used unprompted
His work, family, medicine, appointments, money, held as memory facts and used to be useful without
being asked, e.g. asking whether he has taken his medicine before he remembers it himself.
- It is memory with a purpose, not a bigger store: every fact is one he can see, edit and delete in
  one place, and the settings screen owns that list.
- Facts feed the assistant's context and the radar; they are not a separate hidden model.
- Nothing medical is inferred. The app records what he tells it and asks; it does not advise.
- Depends on the memory batch, so it lands after it.

## Batch list (unchanged, awaiting his ordering)
1 ground + shell (delivered: b00061a5) · 2 conversation · 3 papers · 4 memory ·
5 reminders/watches · 6 voice · 7 text tools · 8 devices · 9 settings consolidation

## Recorded, not started (no doors closed)

4. **Notification gateway.** Reads incoming notifications, groups duplicates, surfaces only what
   matters and holds the rest for one review list. Needs the notification-listener permission, all
   processing on device. It also becomes the source of who is contacting him, feeding memory.
   Constraint: a stranger may refuse that permission at first run, so it must degrade to nothing
   without breaking setup.
5. **"Get me through today."** One spoken command: works through everything pending, does what it can
   itself, returns one ordered list of only what he must do himself.
6. **Paper capture.** Photograph any document, prescription, contract or handwritten note; read it,
   file it, lift any date or amount into the day plan. OCR is settled at PP-OCRv5.

## Prayer-shaped time: state of the work

`prayer/PrayerSense.kt` + `PrayerSenseTest` (7 tests) build the decision in one place:
current prayer, next prayer, minutes left, the gap named by prayers, and the spoken offer with the
three edges (before fajr, after isha, a few minutes before the adhan). Not yet wired to the chat:
the context injection, the "long task" offer in the conversation, and stopping a reply when the
adhan fires are the next step.

## Integration contract (I own the app shell; modules plug in here)

No more instalments: he installs only the finished app. Seven module agents are building subsystems in
parallel. Boundaries every module must land inside:

1. **One store.** Room `AppDb` only. A module brings an `XxxEntity` + `XxxDao`; I register them and own
   the migration. No second database, no SharedPreferences as a data store, files only for blobs.
2. **One day model.** `prayer/PrayerSense` is the only answer to "where are we in the day": current
   prayer, next prayer, minutes left, the gap named by prayers. Nobody recomputes prayer times.
3. **One numerals/time formatter.** `Numerals.outgoing` on anything coming from outside (model, file,
   keyboard) and `Arabic.clock/digits` for anything we format. No module formats its own digits.
4. **One AI gateway.** `net/ChatEngine` for every model call, including the provider chain and the
   Arabic error mapping. No module does its own HTTP.
5. **One speech path.** `voice/VoiceController` (speaking) and `voice/AdhanPlayer` (adhan).
6. **Module shape.** Engine (no Android UI) + entity/dao + a screen or panel I wire into navigation.
   Tests must run without network. Strings must pass `ArabicOnlyTest`.
7. **The app name stays رمزي.** Only what the assistant calls itself inside is a setting, default رمزي.

## Numerals fix (batch 2 defect, from his screenshots)

`Numerals.outgoing()` normalises Arabic-Indic digits (and the Arabic decimal separator) to the chosen
mode before anything is drawn; bubbles go through it. Chat-list fixture no longer hardcodes digits.
`NumeralsOutTest` written; the run window cut the last test execution before results were written, so
it is not yet confirmed green. Next run: run it, then the full suite.

## Mounted in the shell (state at 16:27)

**khallasni** (خلصني من النهاردة) is the only module mounted. Engine in `khallasni/`, entity+DAO in
AppDb v4 with migration 3→4, `Nums.install(AppText)` at startup, `PrayerDaySense` over PrayerSense,
`RemindersSource` as its one real source, `ui/KhallasniFragment.kt` + layouts + a sixth nav tab.
Compiles; KSP accepts the DAO; screen not yet seen rendering.

Unlinked zips in /downloads: prayer-shaped day, paper capture, memory that asks, notification gateway,
self-building screens, private search + lock. Do not claim any of them.

## Ranker (khallasni/Ordering.kt)

Added `Consequence.COMMITMENT(70.0)`: his own stated intention, above informational items, below a
hard same-day consequence, exempt from the stale-age penalty. Reminders report at that rung.
Collision to raise with main: FAMILY(72) sits two points above COMMITMENT(70).

## Guards

- `CharacterGuardTest` exists and FAILS by design: 80 offenders (full stop 38, latin parens 25,
  middle dot 8, plus 7, minus 6, pipe 6, degree 5, ellipsis 4, em dash 3, brackets 2, latin letters).
  It makes `:app:testDebugUnitTest` red until fixed. Do not rewrite strings before main confirms the
  full stop, since the module's cmap list did not mention it.
- Still owed: the clipped-label guard (render every label in its real container at the narrowest
  width and assert the measured width fits), the typography rule as an enforced constraint, and the
  palette aliasing (app warm tokens canonical, module palettes thin aliases).
- Typography rule to enforce: one Arabic family; a display face only for a hero line 26–30sp and up;
  Bold only at 22sp+; nothing from app data or his words below 15sp; chrome may go to 13–14.

## Rules recorded from main, not yet implemented

- Vocabulary: a stretch of day is named after the prayer that opened it. No "الليل".
- Period palette from the prayer module: accent owns the hero/ribbon/clock, gold #FFB020 is warning
  only, on its own tinted surface; below ~360dp drop the two narrowest ribbon labels rather than
  shrinking type.
- Identity module: answer "مين عملك" from data before the model sees the turn; the claim is generated
  from the installed module registry so it can only boast about what is actually there.

## Build delivered at 16:40

`/downloads/Ramzi-mounted-11f9e258.apk`, 19,599,793 B, cert 447aff55…34123, sent to main with a
deviation note: assembleDebug succeeds but the arm64 debug APK is 23.4 MB, over the 20 MB message cap,
so the release build travels instead. assembleDebug / assembleRelease / compileDebugKotlin /
kspDebugKotlin all BUILD SUCCESSFUL. ArabicOnlyTest green, KhallasniCommitmentTest 4/4 green.

Character guard: strings rewritten to the confirmed safe set (period, colon, exclamation, ، ؛ ؟ ٬ « »)
and down to ONE offender: an ellipsis in a home-screen line (`HomeFragment.kt:40`, "الجو: بجيب…").
Guard also now skips regex literals and allows Latin letters, since the fonts have them and
ArabicOnlyTest owns Latin words.

Next run, in main's order and one at a time, verifying each: mount prayer-shaped day (it also becomes
khallasni's second source), then memory-that-asks with its screen, then the rest.

## Mounted at 17:00 (two modules now)

1. **khallasni** — verified rendering (`shot-khallasni.png`).
2. **prayer-shaped day** — engine `prayday/` (engine, model, port, data), `AppDayPorts` over
   `PrayerSense.prayerDayOf/timesFor`, `day_items` entity + DAO in AppDb v5 with MIGRATION_4_5,
   `ui/DayFragment.kt` written in Views (its own screen is Compose). Verified rendering
   (`shot-day.png`, DayShotTest).

Known defects on the day screen, deliberately not fixed (design system owns the look now):
- hero bottom row collides: "المغرب 16:54" and "فاضل 109 دقيقة" touch.
- ribbon uses SlotKind.shortAr (الضحى/الليل) instead of the prayer vocabulary (الشروق/العشاء).

Nav: Material BottomNavigationView hard-fails above 6 items. The bar is now
الرئيسية · المحادثة · يومي · خلصني · التذكيرات · الإعدادات. الفواتير lost its tab (ReceiptsFragment
still compiles); it comes back inside papers.

Typography rule, corrected by main: Kufi stays but display-only (hero 26sp+, Bold 22sp+, never for
his own data), because Kufi's cmap lacks period, colon, exclamation and guillemets. The app itself
carries IBM Plex Sans Arabic only, so this is moot until the design system lands.

Next: design system arrives -> shell rebuilt once against it. Meanwhile function only: memory module,
then papers, notification gateway, self-building screens, search/lock. Do not add card chrome.

## Day screen defects fixed (17:14), verified at 2x

- Hero row collision fixed: marginStart on the clock span, maxLines on both, countdown ellipsizes.
- Ribbon now names prayers: الفجر · الشروق · الظهر · العصر · المغرب · العشاء (ribbonLabel() maps
  SlotKind -> prayer name; slot short names must never be labels again).
- The character guard caught my own middle dot in the day screen's section line; now an Arabic comma.

## Zips held in /downloads (not mounted)

papercapture-fb5f1154 (+note), papers-0bdddb0a / papers-5cc90ea3 (superseded), notification-gateway
e4f51c7c (re-render), secret-module-ea9a1723 (search/hidden/lock), screens-module-4723c34e,
edge-panel, icons, reminders. **No memory module zip has ever arrived** - asked main to forward it.

Next: paper capture's data layer + OCR engine only (design-independent); its four screens wait for
the design system so they are built once.

## Approved plan (17:23) and state at 17:30

**Deletes approved in full:** bottom bar, every top-bar row, card stacks, GroundView, the old type
scale, PeelLayout, ComposerBackdrop, the templates row; يومي and خلصني merge into one page.

**Rebuild order approved:** day+moment as one screen -> action word + composer inside it -> khallasni as
a section -> chat -> reminders folded into the day -> papers (capture/confirm/filed/search) -> settings
as a sheet -> gateway and the rest as sections. Each screen rebuilt once, when its module lands.

**Memory:** drop the old `memories` table in v7, migrate nothing, rename the old MemoryDao. The module's
four tables (memory_fact, memory_question, memory_conversation, memory_pending) fit AppDb; not mounted.

**Size plan, in order, with measured deltas:** subset font to two weights, OCR model to first-use
download, then Compose. 20 MB cap stays. One display face (Noto Naskh per the design), subset, max 150 KB.

**APK measurement (19.67 MB total):** dex 15.78 (80%), adhan mp3 1.12, five TTFs 1.19 (~240 KB each),
arsc 0.67. Next lever after assets is R8 full mode + dropping unused AndroidX, not assets.

**Mounted modules:** khallasni, prayer-shaped day (both verified in pixels), paper capture DATA layer
(entity+DAO+engine, AppDb v6), plus PaperLinks (day agenda + khallasni source) with 3 tests.

**Tests green:** CharacterGuard, ArabicOnly, DayShot, KhallasniShot, PrayerDayTimes 4/4,
KhallasniCommitment 4/4, PaperStore, PaperLinks 3/3.

## Size work (main's order at 17:57): delete dependencies, not shrink them

Baseline: release APK 19,599,793 B; dex 15.78 MB; code by package: androidx 4.68 (datastore 0.76 +
preferences 0.67 + protobuf 0.63 = 2.06), com.google 2.24 (material 1.16, gms/ML Kit 0.87), kotlin 0.98,
kotlinx 0.61. material-icons-extended absent.

Delete in this order, measuring the APK after EACH:
1. **material** (1.16 + constraintlayout 0.71): the design deletes cards, bottom bar, top bars. Replace
   real usages with the design module's composables; name anything that genuinely needs a Material
   primitive instead of keeping the dependency for it.
2. **ML Kit** (0.87 + model): papers starts from the capture row, not an image. Remove until OCR exists.
   ReceiptOcr.kt is the only consumer today.
3. **datastore** (2.06): SettingsStore already rewritten over SharedPreferences and compiling; the
   artifact is still declared only because removing it changes graph resolution offline
   (androidx.tracing 2.0.0 and kotlin-stdlib-jdk7 1.9.10 are not cached). Try
   exclude(group = "androidx.tracing", module = "tracing") on the remaining deps; if it still fails,
   report the exact unresolved coordinates and stop.

Why deleting beats shrinking, for the report: R8 removes unused code but keeps the library on the
classpath, so the next commit can quietly start using it again. Deleting the library makes that
impossible.

Build-window facts measured: compileReleaseKotlin cold >100s (cut), warm 21s; minifyReleaseWithR8 alone
>105s (cut twice); detached/nohup builds are killed by the sandbox when the command returns (pid 4081
was a zombie at 51s). So R8 needs a smaller input or a longer window.

## State at 18:02 (deletions in progress)

**ML Kit removed** (code + gradle). ReceiptOcr returns "" from both extraction entry points; the caller
already shows the Arabic "مقدرتش أقرا حاجة" line; parse() untouched. R8 and resource shrinking turned
OFF so every measurement is comparable to the 19,599,793 baseline.

**Blocked removals with reasons:**
- material + constraintlayout: theme parent is Material3 and every dialog is Material. Order must be:
  port design module's pure-Kotlin half -> rewrite 4 composables as custom Views -> delete material.
  constraintlayout is transitive from material (2.2.1, not cached).
- datastore: SettingsStore already on SharedPreferences and compiling; artifact removal breaks offline
  resolution — missing androidx.tracing:tracing-ktx:2.0.0 and androidx.tracing:tracing-android:2.0.0
  and kotlin-stdlib-jdk7:1.9.10. No network in this sandbox.
- WorkManager: real usages Scheduler, ReminderWorker, DailyWorker, BootReceiver, MasaadApp
  Configuration.Provider. Needs an AlarmManager rewrite of the prayer scheduling path.
- appcompat: entangled with material's theme; main said leave it rather than break the theme.

**Tree state:** ML Kit edit not yet compiled (release build cut twice at 100s). Next run: compile, then
measure, then the APK.

**Decision recorded from main:** the app does NOT adopt Compose. Port RamziPalette/sky/tokens/scale/
contrast/strip as pure Kotlin; rewrite RamziChrome, MomentBlock, PrayerAxis, ActionWord as custom Views.
The Compose module stays as the pixel reference and wins any disagreement.

## Signing gate and the design surface (run of 2026-12-14 18:26)

- `verifySigning` task in `app/build.gradle.kts`: apksigner --print-certs on every APK
  under `outputs/apk/release`, fails unless SHA-256 == 447aff55...34123.
  `assembleDelivery` is `finalizedBy` it (via `tasks.configureEach`, because
  `tasks.named("assembleDelivery")` fails at configuration time - AGP creates it late).
  Proven to bite: it failed the build on the debug APK (cert 6a39722d...36dc8).
- `app/src/main/java/eg/masaad/app/RamziSky.kt`: the colour model ported from
  RamziColor.kt only (never sky.py). ACCENT_CHROMA 0.12, guard after the clamp,
  thread with hue unwrapped + clamped to 120..300 + slew-limited to 20 deg/hour.
- `app/src/main/java/eg/masaad/app/RamziViews.kt`: RamziChromeView, MomentBlockView,
  ActionWordView, PrayerAxisView + solveAxisRows + estimatedUnitWidthDp + stripTrailing.
  Compiles; NOT yet placed on any page, NOT yet seen rendering.
- `app/src/test/java/eg/masaad/app/RamziSkyTest.kt`: prints the seven instants and the
  hourly thread; asserts band, 5:1 accent contrast, and thread step <= 20 degrees.
- AXIS_* constants added to RamziScaleAndroid.
- TODO next: put the four Views on the day page, rebuild (two calls), screenshot and
  inspect the pixels, then send the APK + size + versionName + keystore answer.

### Design surface mounted on the day page (2026-12-14 18:53)

- fragment_day.xml: RamziChromeView (chrome), MomentBlockView (moment), PrayerAxisView
  (axis), ActionWordView (banner action). Ribbon, hero card, hero_bar, hero_left/right,
  place and clock_chip removed from the day page.
- DayFragment: paints the sky (SkyDrawable), fills chrome/moment/axis from NowView,
  sets list + foot colours from the palette. `paintAxis` builds the six PrayerAnchors
  from plan.times, current = slot.opensWith, nowMinute from now.
- RamziSkyBackdrop.kt: SkyDrawable, the four stops at token fractions + 42% floor.
- Axis defects found in pixels and fixed: right-aligned box extents, px vs dp width
  mix, greedy row solver replacing the brute force (no valid arrangement existed).
- Release APK /downloads/Ramzi-design-78017ce9.apk 17,975,956 B, vc 7, vn 2.0,
  cert 447aff55...34123, verifySigning green.
- Note: Robolectric tests need JAVA_HOME=jdk21; the APK build uses jdk17.
- Next: item rows + bottom bar still old style; axis has dead air; Latin digits in
  the prayer times; then the papers pages.

### Vertical axis, surface tokens, navigation (2026-12-14 19:33)

- VerticalPrayerAxisView: curved thread (BEND * sin(|altitude|)), prayers mapped into the
  safe area with AXIS_SAFE_PAD = 120 design px, label de-collision with elbow leaders,
  time before name, current prayer in accent + bloom, now dot with altitude-scaled glow.
- SkyDrawable: 64-sample OKLab ramp (skyRamp), horizon fraction from the sun, grain tile.
- Tokens: 8pt grid pass (GAP_M 48, GAP_L 72, GAP_XL 96, GAP_XXL 144, ACCENT_DOT 24,
  TICK 24, UNDERLINE_GAP 24); MARGIN back to 96 design px (32dp) - 144 broke the axis
  geometry because AXIS_LABEL_WIDTH is a constant; the reference's 48dp margin needs a
  measured label column first.
- Navigation: BottomNavigationView removed; swipe (fling) between destinations and
  chrome tap opens the destination list. Home removed from the list (يومي covers it).
- Numerals: Latin always, toggle removed from settings, 4 remaining Hindi-digit hits are
  OCR input parsers and one comment.
- Screens still old: المحادثة, خلصني, التذكيرات, الإعدادات (rendered, not rebuilt).
- Next: label column measured from fonts (48dp margin + clamp so the thread never enters
  it), then the four screens one at a time, then reminders setup, phone control, papers.

### One surface, one language (2026-12-14 19:55)

- MainActivity: TABS holds only يومي; bottom bar deleted earlier; swipe + destination
  dialog inert; openDestinations returns early. SkyDrawable on the root.
- DayFragment: 60s ticker recomputes palette/moment/axis; chrome tap is a no-op now.
- Settings: chrome + naskh title, hairline rows at 48dp, values in the accent, slider
  track/handle accent and 2dp, RamziToggle takes the palette (no hardcoded gold).
- Khallasni: chrome + moment + hairline rows, rank pill deleted, palette inks.
- MomentBlockView shrinks the display line to fit the measure (no overflow).
- Still to do: fold receipts/reminders/settings into surface states or delete them;
  label column clamp test at fontScale 1.3; voice (capture, intent contract with
  agent-01M9TFRJVHNE3T9FNKMVW73YR7, action execution, surface state machine).
- Chat screen still has a composer + transcript: violates the rules, unreachable.

### Mark matrix, hamza correction, خلصني defects (2026-12-14 20:15)

- Mark matrix: every mark (أ آ ؤ ئ إ), a fully vocalised line and a vocalised line with hamza
  below, at 30/44/60, in the naskh cut and Plex semibold, rendered one word per row at native
  resolution through both a bare Paint and a real TextView. **All correct in both faces.**
- Correction: the earlier claim "the naskh cut misplaces the hamza below an alef" was a misread
  of a canvas that packed the three sizes into overlapping columns. Measured in font units, both
  faces centre the hamza on its own alef; Plex draws it 1.8x wider (228 vs 128 units) and closer.
  Plex semibold stays the display face on weight and width. Recorded in INTEGRATION.md.
- MomentBlockView: `contextBelow` was set and never read, so the small line always drew above the
  display line and landed in the chrome row. onDraw now honours it; خلصني, اليوم and الإعدادات
  set it. Verified on اليوم and خلصني.
- خلصني empty state: moved from a 13sp line pinned under the scroll area into the page itself,
  20sp in ink, centred in the content area, with a verb («ارتاح، وأنا هقولك أول ما يبقى فيه
  حاجة»). New `renderEmptyFixtureAt(epochMillis)`.
- Night floor verified on the page: sky at 21:40 is a dark navy gradient with the horizon lifted,
  not black.
- Two-times renders: `/downloads/kh-{morning,night,morning-empty,night-empty}.png`, 07:10 and 21:40.
- Frozen by the user: no navigation refactor, no folding surfaces into one, no deletions, until
  he says what page 1 is. Defects are fixed in place in the meantime.
- Not proven: nothing on a real phone; الإعدادات not re-rendered since the context-below change;
  the خلصني page with real content still ends around two thirds of the screen.
