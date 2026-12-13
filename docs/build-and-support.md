# Build toolchain and support policy

All versions live in [gradle/libs.versions.toml](../gradle/libs.versions.toml). Change them together, in one pull request, and update this page.

| Item | Version | Why |
| --- | --- | --- |
| JDK (build) | 21 (Temurin in CI) | Required by AGP 9. Bytecode targets Java 17 |
| Gradle wrapper | 9.9.4, checksum-validated in CI | Newest stable at bootstrap. Compatible with AGP 9.5 |
| Android Gradle Plugin | 9.5.3 | Newest stable. Uses AGP 9's built-in Kotlin support |
| Kotlin | 2.5.0, with the Compose compiler plugin at the same version | Newest stable |
| KSP | 2.3.15 | Room annotation processing |
| compileSdk | 37.1 | Compose 1.13 (BOM 2026.12.00) refuses to build against anything lower. This was confirmed by the build, not assumed |
| targetSdk | 36 | Google Play requires new apps and updates to target Android 16 (API 36) from 31 August 2026. Android 17 (API 37) is available. Moving to it opts into new runtime behaviour, so it waits for Android 17 emulator and device runs. Lint's `OldTargetApi` check is disabled for that reason only |
| minSdk | 29 (Android 10) | See below |
| Media3 | 1.11.1, every artifact | One tested version. Unstable APIs are confined to `:media` and marked with `@OptIn` at each use |
| Room | 2.8.5 with the bundled SQLite driver 2.7.1 | Same SQLite build on every device and in JVM tests |

## Minimum Android version: 10 (API 29)

- **Exactly-once publishing** relies on MediaStore pending items (`IS_PENDING`), available from Android 10. On earlier releases a file becomes visible as soon as it is created, so a crash could leave a partial video in the gallery. That is the failure the engineering guide forbids.
- **Scoped storage and the photo picker** need no storage permission from Android 10.
- `MediaCodecInfo.isHardwareAccelerated`, used to report the encoder in preflight, is API 29.

Supporting Android 8–9 would need a separate publishing path through a user-chosen document, plus its own device testing. Revisit this if usage data from the target audience shows meaningful demand.

## Background export by Android version

| Android | Behaviour |
| --- | --- |
| 15 and later | Foreground service of type `mediaProcessing` with a progress notification. Handles the six-hour budget timeout by pausing with verified work kept |
| 10–14 | Export runs while Rakho is visible. Leaving the app pauses it, and the user resumes in the app. The engineering guide requires this until a background path for these releases has passed review |

## Modules

| Module | Kind | Contains |
| --- | --- | --- |
| `:domain` | Kotlin/JVM | Timeline, edits, undo, render plan, section reuse, job state, publishing, preflight. No Android dependency |
| `:data` | Android library | Room entities, DAOs and repositories; exported schemas in `data/schemas` |
| `:media` | Android library | Media3 rendering, verification, assembly, publishing, probing and capability checks |
| `:app` | Application | Compose UI, export coordinator and service, preferences |

## Known build-environment notes

- Robolectric downloads large runtime jars from Maven Central on first use. A container that Central rate-limits cannot run the Robolectric tests or lint locally until the limit clears. CI runners are unaffected.
- ffmpeg 6.1's `drawtext` does not form Bengali conjuncts. The fixture generator therefore draws text with Pillow and raqm (see [tools/fixture/README.md](../tools/fixture/README.md)).
