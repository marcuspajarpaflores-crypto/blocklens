# BlockLens — build it into an installable app (phone only, no PC)

BlockLens is a **separate Android app**. It reads the game's screen through Android's
Accessibility Service and draws a floating overlay that highlights the best squares for
the pieces in your tray. It never modifies, patches or repackages the game.

This guide turns the source in this folder into an `.apk` you can install — using only
your phone's browser. Nothing here needs a computer.

---

## What you need

- An Android phone (Android 8.0 / API 26 or newer).
- A free **GitHub** account. Sign up at <https://github.com/signup> if you don't have one.
- About 10 minutes of tapping, plus 3–6 minutes of waiting for the build.

You do **not** need: Android Studio, a JDK, a PC, a paid account, or a Google Play
developer account.

---

## Step 1 — Put the project on GitHub

The build runs on GitHub's free servers, so the code has to live in a GitHub repository.

1. On your phone, open <https://github.com> and sign in.
2. Tap **+** (top right) → **New repository**.
3. Name it `blocklens`. Leave it **Public** (private also works, but public is simpler).
   Do **not** tick "Add a README". Tap **Create repository**.
4. On the new empty repo page, tap **uploading an existing file** (or **Add file** →
   **Upload files**).
5. Unzip `blocklens-source.zip` on your phone first (Files app → tap the zip → Extract).
6. In the upload page, tap **choose your files** and select **everything inside** the
   unzipped `blocklens` folder — including the hidden `.github` folder if your file
   picker shows it. If your picker cannot select folders, upload the files in two
   passes: first the top-level files (`build.gradle.kts`, `settings.gradle.kts`,
   `gradle.properties`, `gradlew`, `gradlew.bat`, `.gitignore`), then use
   **Add file → Upload files** again for the `app`, `gradle` and `.github` folders.
7. Scroll down, tap **Commit changes**.

> **Easier alternative:** install the GitHub mobile app, or use the **Working Copy**
> app on iOS / **Termux** on Android to `git push` the folder. Any way that gets the
> files into the repo works.

---

## Step 2 — Let GitHub build the APK

The repo already contains `.github/workflows/build-apk.yml`, which builds a debug APK
automatically.

1. In your repo, tap the **Actions** tab.
2. If asked, tap **I understand my workflows, go ahead and enable them**.
3. A run named **Build APK** starts by itself (if not, tap **Build APK** → **Run
   workflow**).
4. Wait for the green tick — usually 3–6 minutes. Tap the run to watch the log.

---

## Step 3 — Download and install

1. Open the finished run. Scroll to **Artifacts** at the bottom.
2. Tap **BlockLens-debug-apk** to download it. It arrives as a `.zip`.
3. Unzip it — inside is `app-debug.apk`.
4. Tap the `.apk`. Android will warn that the file is from an unknown source:
   tap **Settings** → allow **Install unknown apps** for your browser/Files app →
   go back → **Install**.
5. Open **BlockLens**.

> If your phone refuses to install, check that "Install unknown apps" is allowed for
> the app you opened the APK from (Chrome, Files, etc.).

---

## Step 4 — Set BlockLens up (in the app)

The main screen lists the steps in order. Do them once.

1. **Screen reading service** → tap **Open accessibility settings** → find
   **BlockLens** → turn it **on** → confirm the warning. This is what lets BlockLens
   see the game's grid. It only observes; it cannot tap or type in the game.
2. **Draw over other apps** → tap **Allow drawing over apps** → turn BlockLens **on**.
3. **Screen capture** → tap **Start screen capture** → **Start now**. Most games draw
   their board on a canvas, so this is the reliable way to read the cells. Nothing is
   recorded, saved or uploaded — frames are reduced to 64 cell colours and dropped.
4. **Align the grid** → open the game first, then tap **Align grid to the game**.
   Drag the green box over the game's 8×8 board, pinch or use **−/+** to fit it, tap
   **Test read** to confirm the cell count looks right, then **Save**.
5. **Your current pieces** → tap **Choose pieces in the tray** and tap the shapes you
   have. Up to three. Tap again to remove.
6. Turn the **Overlay** switch on.

Now switch to the game. A small dark bubble appears with the combo, the points the
move is worth, and how many lines it clears. The board shows:

- **green squares numbered 1** — the best placement,
- **amber squares numbered 2** — the runner-up (turn it off in the app if you like).

**Bubble controls:** tap = re-read and re-solve. Hold and drag = move it.

---

## Step 5 — Playing with it

- After each move, tap the bubble (or just wait — the overlay re-reads whenever the
  game's screen changes).
- Tell BlockLens about the combo: on the main screen use **Scored a clear**,
  **No clear**, or **Reset**. The solver multiplies by the combo you set, so keeping it
  accurate is what makes the suggestions match the real score.
- If a cell is read wrong, use **Edit the board manually** on the main screen: tap the
  cells to match the game, then **Solve**. This also works with screen capture turned
  off entirely.

---

## How the solver decides "best"

- **Grid:** 8×8.
- **Clearing:** a completed row and a completed column each score and delete their
  blocks.
- **More lines at once is worth much more.** Base points for clearing *n* lines in one
  move: 10, 40, 90, 160, 250, 360, 490, 640 for n = 1…8. That is
  `10n + 10n(n−1)` — the quadratic term is the "more at once" bonus.
- **Combo:** scoring at least once per 3-block cycle builds it. It starts at ×1 and
  goes up by 1 for every scoring move. It breaks back to ×1 when a whole 3-block cycle
  passes with no scoring move. A move's points are `base × combo`.
- **Search:** for one piece it checks every rotation at every position (exhaustive).
  For two or three pieces it runs a beam search over every ordering of the tray,
  keeping the best 40 distinct boards at each depth, scored by
  `points earned + a positional heuristic` (near-complete lines are worth a lot,
  buried holes and a crowded board are penalised). On a phone this takes tens of
  milliseconds.

The rules live in `app/src/main/java/com/blocklens/solver/core/Scoring.kt` — change the
constants there if your game's numbers differ, and the search follows automatically.

---

## Troubleshooting

| Symptom | Fix |
|---|---|
| "Can't see the board" | Re-do **Align the grid**; make sure **Start screen capture** is running (a notification should be visible). |
| Highlights are offset from the real board | The grid is misaligned — re-align, and re-align after rotating the phone or changing the game's zoom. |
| Everything reads as filled / empty | The game's block colours are too close to its background. Lower the threshold in the app, or use **Edit the board manually**. |
| No suggestion appears | No pieces selected (step 5), or the piece genuinely has no legal spot. |
| Overlay disappears | Android may have stopped the accessibility service. Re-open accessibility settings and turn BlockLens back on. |
| Build fails on GitHub | Open the failed step's log and read the last red lines. Most often the `.github` folder was not uploaded — add it and push again. |

---

## What this app does and does not do

- **Does:** read the screen of another app, solve the board, draw a highlight overlay,
  toggle on/off.
- **Does not:** modify, patch, repackage, decompile or automate the game. It sends no
  taps and no input of any kind to the game — the accessibility config deliberately
  does not request gesture capability.
- **Does not:** record, store or upload your screen. Frames are read in memory and
  discarded.

Use it only where the game's own terms allow third-party helpers.

---

## Project layout

```
blocklens/
├── .github/workflows/build-apk.yml   cloud build → APK artifact
├── build.gradle.kts                  root build config
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat             Gradle wrapper
├── gradle/wrapper/                   wrapper jar + properties
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/                      strings, theme, icons, service config
        └── java/com/blocklens/solver/
            ├── core/                 Board, Piece, Scoring, Solver  (pure Kotlin)
            ├── capture/              GridGeometry, PixelReader, NodeTreeReader, ScreenCapture
            ├── overlay/              OverlayController (the floating layer)
            ├── service/              BlockLensAccessibilityService, CaptureService
            ├── prefs/                Settings
            └── ui/                   MainActivity, CalibrationActivity,
                                      PiecePickerActivity, BoardEditorActivity
```

`test/` holds the JVM test harnesses used to verify the solver and the pixel reader
(not part of the app build).
