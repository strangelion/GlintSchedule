# AGENTS.md — GlintSchedule Development Guide

This file gives AI coding agents the architectural context, hard invariants, and workflows required to safely modify **GlintSchedule (琉课)**.

## Project Overview

- **Package**: `com.glintschedule.app` (preserved for seamless in-place upgrades)
- **Language / UI**: Kotlin 2.1.20 + Jetpack Compose (Material 3)
- **Persistence**: Room 2.7.1 (`GlintScheduleDatabase`, currently `version = 2`)
- **Serialization**: `kotlinx-serialization-json` 1.8.1
- **License**: GNU AGPL-3.0 (`LICENSE`)
- **Build Target**: `compileSdk = 36`, `minSdk = 26`, `targetSdk = 36`, JVM 17

## Hard Architectural Invariants (DO NOT Violate)

1. **Zero WebView in Main Process**: `android.webkit.*` may ONLY be imported in `app/src/main/java/com/glintschedule/app/ui/importer/PortalImportActivity.kt`, which runs in `android:process=":importer"` and destroys its WebView immediately upon finishing.
2. **Zero Background Polling**: Do not add `WorkManager` periodic loops, foreground polling services, or `while(true)` timers. Use `AlarmManager` (`setAlarmClock` / `setExactAndAllowWhileIdle`) and native `Chronometer` notifications (`setUsesChronometer(true)` + `setChronometerCountDown(true)`).
3. **Pure Engine & Parsers**: Keep `engine/ScheduleCalculator.kt`, `util/WeekMaskUtils.kt`, `importer/CourseImportParsers.kt`, and `importer/SchoolRegistry.kt` free of Android UI dependencies so JUnit4 tests run quickly on JVM.
4. **Always Reschedule After Mutations**: Every schedule/exception/day-swap/automation write in `ScheduleRepository` must call `onScheduleMutated()` so alarms and widgets stay in sync.
5. **Respect Back-to-Back Classes**: Post-class audio/brightness restoration and Hail re-freezing must respect `keepStateDuringBackToBack && hasImminentNextClass`.
6. **Manifest `<queries>`**: On Android 11+, any external app targeted for explicit status detection (e.g., `com.aistra.hail`, `me.piebridge.brevent`, `moe.shizuku.privileged.api`) must stay declared under `<queries>` in `AndroidManifest.xml`.

## Key Modules

- `app/src/main/assets/schools/school_registry.json`: Bundled searchable university registry.
- `docs/SCHOOL_ADAPTER_AGENT_GUIDE.md`: **Read this before writing or modifying any school import adapter!**
- `app/src/main/java/com/glintschedule/app/engine/ScheduleCalculator.kt`: Resolves regular sessions + `DaySwapEntity` (`HOLIDAY`, `USE_WEEKDAY`) + `CourseExceptionEntity` (`CANCELLED`, `MOVED`, `EXTRA`, `EXAM`) + conflict detection.
- `app/src/main/java/com/glintschedule/app/engine/AutomationExecutor.kt`: Audio/DND/brightness snapshot & restore, Hail Intent API dispatch (`UNFREEZE`, `LAUNCH`, `FREEZE`, `UNFREEZE_TAG`, `FREEZE_TAG`, `FREEZE_AUTO`, `FREEZE_NON_WHITELISTED`), Tasker/MacroDroid broadcasts.
- `app/src/main/java/com/glintschedule/app/importer/PortalParsersJs.kt`: Built-in DOM parsers + self-contained `AISchedule` compatibility runtime.

## Build & Verify Commands (Windows PowerShell)

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
.\gradlew.bat testDebugUnitTest assembleDebug
```

Also verify the WebView isolation invariant before finishing changes:

```powershell
Get-ChildItem -Path "app\src\main\java" -Recurse -Filter "*.kt" | Select-String -Pattern "android\.webkit"
```
Only `PortalImportActivity.kt` should appear.
