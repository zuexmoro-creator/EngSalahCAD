# Licensing note (important — read before distributing)

EngSalahCAD links against [LibreDWG](https://www.gnu.org/software/libredwg/)
to read real `.dwg` files (and `.dxf`). LibreDWG is licensed under the
**GNU GPL v3.0-or-later**, which is a "copyleft" license.

This has a direct consequence: **the compiled APK — including this app's
own Kotlin/Compose/JNI code — must also be distributed under GPL-3.0-or-later.**
In practice that means:

- The full source code of the app (this repository) must stay available to
  anyone who receives the APK.
- A modified version you distribute must also be released under the GPL,
  with its source available.
- You cannot ship this app as closed-source, and you cannot sell it under
  a proprietary license without replacing the DWG-reading engine with a
  non-GPL one (e.g. a commercial SDK such as the Open Design Alliance's
  Drawings SDK, or Autodesk Platform Services).

This was a deliberate choice (discussed and agreed on when the project was
scoped) in exchange for reading real DWG files for free, instead of only
DXF or a paid conversion API. If that trade-off changes, the DWG engine is
isolated behind `app/src/main/cpp/jni_bridge.c` and `DwgParser.kt`, so it
can be swapped later without touching the rest of the app.
