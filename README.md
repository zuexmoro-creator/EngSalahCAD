# EngSalahCAD

A native Android DWG/DXF viewer — Phase 1 of a staged roadmap toward a
fuller mobile CAD app.

## What works right now (Phase 1)

- Open a real `.dwg` or `.dxf` file (via the system file picker / "Open with")
- Renders: `LINE`, `CIRCLE`, `ARC`, `LWPOLYLINE`, `TEXT`
- Pan and zoom (pinch, two-finger drag, "fit to screen" button)
- Layers panel: toggle each layer's visibility on/off
- **"نقطة XYZ" (Point Label) tool**: toggle it on, then tap anywhere on the
  drawing to drop a marker and read that point's `X`, `Y`, `Z` drawing
  coordinates

## Roadmap

See the task list in the project history / issues for the staged plan:
Phase 2 (draw/edit tools: line, circle, rectangle, polyline, move, erase,
snap, undo/redo), Phase 3 (dimensions, text, blocks, save as DWG/DXF),
Phase 4 (command line, precise coordinate entry, full layer manager).

## Architecture

- UI: Kotlin + Jetpack Compose (`app/src/main/java/com/engsalah/cad/ui`)
- Parsing model: `app/src/main/java/com/engsalah/cad/model`
- Native bridge: `app/src/main/cpp/jni_bridge.c`, called from
  `DwgParser.kt`
- DWG/DXF engine: vendored [LibreDWG](https://www.gnu.org/software/libredwg/)
  under `app/src/main/cpp/third_party/libredwg/`, cross-compiled for
  Android via CMake/NDK (`app/src/main/cpp/CMakeLists.txt`)

## ⚠️ License

This app links against LibreDWG (GPL-3.0-or-later), which means the whole
app is GPL-3.0-or-later too. **Read [LICENSE_NOTE.md](LICENSE_NOTE.md)
before distributing a build of this app.** Full text in `COPYING`.
See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for attribution.

## Building

Requirements: JDK 17+, Android SDK (platform 34, build-tools 34.0.0),
NDK 26.3.11579264, CMake 3.22.1.

```bash
./gradlew assembleDebug
# APK at app/build/outputs/apk/debug/app-debug.apk
```
