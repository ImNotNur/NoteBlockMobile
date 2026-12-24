# NoteBlock Mobile

An Android mobile version of **Note Block Studio** built with **Kotlin**, **Jetpack Compose**, and **Material 3**.

> **Note:** This project is **AI-assisted** — designed, directed, and tested on real Android hardware by the author, with code generation and debugging assistance from AI.

## Features
- **16 Minecraft Note Block Instruments** — Harp, Double Bass, Bass Drum, Snare, Click, Guitar, Flute, Bell, Chime, Xylophone, Iron Xylophone, Cow Bell, Didgeridoo, Bit, Banjo, and Pling synthesized procedurally in real time (44.1 kHz PCM, no proprietary assets).
- **Adaptive Portrait & Landscape UI** — Tuned layouts for phones and tablets with seamless rotation during playback.
- **Playable 25-Key Piano** — Exact Minecraft note block range (`F#3`–`F#5`, clicks `0–24`), click/note label toggle, `-1 / 0 / +1` octave preview shift, and live recording mode.
- **Multi-Layer Step Sequencer** — Tap-to-toggle grid, playhead, layer mutes, loop toggle, undo/redo, and tempo control (`2–20 TPS`).
- **MIDI Import & Minecraft Octave Limiter** — SMF Format 0/1 parser with 4 octave-limiting strategies (*Fold Octaves*, *Clamp*, *Smart Transpose + Fold*, and *Split Across Instruments*) plus channel 10 percussion mapping.
- **Export to `.mcworld` & `.nbs`** — Exports a Bedrock Edition creative flat world (`.mcworld`) with note blocks, instrument base blocks underneath, a lever starter, and a redstone repeater spine, or Open Note Block Studio v5 (`.nbs`).

## Build
```bash
gradle testDebugUnitTest assembleDebug
```
The compiled debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
