# Calibrating Keyboard

An Android keyboard that learns where *your* fingers land and shifts each key's touch
target to match. If you think you're hitting **B** but keep getting **N**, it notices and
moves B's hit area toward where you actually tap.

## How it works

- Touches are converted to *key units* (1 letter key = 1.0 wide), so what's learned is
  independent of screen size and orientation.
- Each letter key tracks the average offset between where you tap and where the key is
  drawn. Keys with few samples borrow from your overall bias ("I tap low on everything").
- A touch is decoded to the letter whose **learned** centre is nearest — the keyboard looks
  normal, but the invisible hit areas are yours.
- **Guided calibration:** type a few pangrams; each tap is recorded against the letter that
  was asked for, so the data is unambiguous.
- **Passive learning:** while you type, a tap followed by backspace and then a *neighbouring*
  letter is treated as a missed attempt at that neighbour.

## Layout

- `core/` — pure Kotlin (no Android): layout geometry, the touch model, decoder, calibration
  session, passive learner. Unit-tested, including a simulated sloppy typist.
- `app/` — Android: the `InputMethodService` (letters, symbols and more-symbols layers, settings panel, themes), keyboard view, calibration screen, setup screen.

## Build & run

Core tests (only a JDK needed):

    ./gradlew :core:test

Android app: open the folder in Android Studio (or set `ANDROID_HOME`), then run the `app`
configuration on a device/emulator. On the phone: open the app → enable the keyboard →
choose it → **Calibrate**.

## Known limitations / ideas

- Space, punctuation, enter and the edge keys learn too, but shift/backspace/enter only through your overall bias (they are not in the calibration phrases).
- No autocorrect, suggestions or long-press yet.
- Next: per-key spread (wider zones for sloppier keys), using a dictionary to resolve
  ambiguous taps, separate profiles for one-handed/two-handed typing and landscape.
