# INTEGRATION

Notes that stop a later agent from repeating a mistake that already cost time here.

## The hamza, and the claim that the naskh cut is broken

14 Dec: I reported to the user that the naskh cut misplaces the hamza below an alef at display
sizes, and the user chose Plex semibold as the display face on that basis. **The claim was wrong.**
The canvas I judged from drew 30/44/60 in overlapping columns, so a neighbouring word's hamza sat
where I read a detached mark.

Measured afterwards in the fonts' own units, no rendering involved (`fontTools`, contours of the
precomposed glyphs):

| | naskh cut, U+0625 | Plex semibold, U+0625 |
|---|---|---|
| hamza contour centre vs alef stem centre | 134 vs 125.5 (advance 256) | 127 vs 117.5 (advance 235) |
| hamza contour width | 128 units | 228 units |
| gap from baseline to hamza top | 57 units | 37 units |

Both faces put the hamza on its own letter. Plex draws it 1.8x wider and closer to the letter,
which is why it reads cleaner at 44 and 60.

**Rule for whoever reads this:** the naskh cut is not broken. Plex semibold is the display face by
the user's decision, on weight and width, not on a defect. Do not re-open the question with
"the naskh cut misplaces marks" as a premise.

**Method rule:** never judge a mark, a letter or a glyph from a scaled crop or a canvas that packs
several sizes into one row. One word per row, native resolution, then measure in font units if the
picture is ambiguous.

## Render and build

- APK builds: JDK 17 (`/downloads/toolchain/jdk17`). Robolectric tests: JDK 21 (`/downloads/toolchain/jdk21`), SDK 36.
- `ANDROID_HOME=/downloads/toolchain/android-sdk`, gradle at `/downloads/toolchain/gradle/bin`, always `--no-daemon --offline`.
- Two gradle invocations are normal; the first often hits the time ceiling and the second finishes off cache.
- Every APK must pass `verifySigning` (SHA-256 `447aff55880a96e74dfa16f0bcf8fb8b775a2438d8c0a13c88d92a4722344123`) before it ships.

## Surface rules in force

- Display voice: Plex semibold, applied everywhere at once (`RamziFonts.display`).
- Arabic letter spacing is zero everywhere: tracking breaks the joins.
- Latin numerals always.
- The font set lacks parentheses, middle dot, +, -, em dash, degree, ellipsis. Safe set: `.` `:` `!` `،` `؛` `؟` `٬` `«` `»`.
- Nothing half-built appears in the build: an unfinished piece is absent, not greyed out.
