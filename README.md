# Rakho for Android

A local video editor for creators who need to finish an export after a problem with one clip. The repository holds the Android app, the 24-screen design v1.0.0 and the reference test media. Recovery is experimental and stays behind an opt-in until it passes the [physical device matrix](docs/quality-and-release.md).

[Download the full design](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-Android-Design.zip) · [All 24 screens as PNGs](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-All-24-Screens.zip) · [Production guidelines](docs/engineering.md) · [Milestones](https://github.com/devzahirul/rakho-android/milestones)

![Rakho Studio, Bangla timeline and Export Rescue](design/Preview.png)

## Build, test and try it

- **Preview APK for testers:** every push publishes [rakho-preview.apk](https://github.com/jowelAIUB/rakho-android/releases/download/preview/rakho-preview.apk) (Android 10 or later). Report problems with the **Preview feedback** issue form.
- **Build:** `./gradlew assembleDebug` with JDK 21. Versions and the support policy are in [docs/build-and-support.md](docs/build-and-support.md).
- **Tests and CI:** unit, Robolectric, instrumented and emulator end-to-end layers are described in [docs/ci-cd.md](docs/ci-cd.md).
- **Reference media:** the [Dhaka Diaries fixture and frame verifier](tools/fixture/README.md), and the [host proof of Export Rescue](docs/export-rescue-proof.md).

## Try the recovery flow in the design demo

Extract the full design ZIP, open `Rakho/Rakho.html` in a browser and select **16 · Export Rescue**. Choose **Preview fix**, drag the divider and select **Use copy & resume**. The prototype illustrates the interaction offline. Both sides use the same sample image.

In the example a 40-second reel fails at 00:34. Eight verified sections cover the first 32 seconds. If the repair affects only the last clip, the renderer can reuse those sections and rebuild eight seconds of video. The final audio mix and file verification still cover the whole timeline. The first milestone tests whether this works on actual devices.

[See the recovery board](design/Export-Rescue.png) · [Read the Bangla research](design/Research-BN.md) · [View the 24-screen poster](design/All-24-screens.png)

## Screen downloads

Each smaller ZIP includes four 1236 × 2676 PNGs and their design board. The full handoff also includes the offline demo, research, editable design source and font and icon notices.

| Screens | Open the board | Download |
| --- | --- | --- |
| 01–04 | [Welcome, Studio, selection and arrangement](design/Boards/01-start-a-project.png) | [ZIP](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-01-start-a-project.zip) |
| 05–08 | [Timeline, trim, audio and looks](design/Boards/02-edit-the-timeline.png) | [ZIP](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-02-edit-the-timeline.zip) |
| 09–12 | [Bangla captions, canvas and cover](design/Boards/03-style-the-story.png) | [ZIP](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-03-style-the-story.zip) |
| 13–16 | [Settings, checks, progress and rescue](design/Boards/04-export-recover.png) | [ZIP](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-04-export-recover.zip) |
| 17–20 | [Repair preview, resume, save and queue](design/Boards/05-finish-share.png) | [ZIP](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-05-finish-share.zip) |
| 21–24 | [Projects, history, relinking and preferences](design/Boards/06-manage-projects.png) | [ZIP](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/Rakho-06-manage-projects.zip) |

[Release files and notes](https://github.com/devzahirul/rakho-android/releases/tag/design-v1.0.0) · [SHA-256 checksums](https://github.com/devzahirul/rakho-android/releases/download/design-v1.0.0/SHA256SUMS.txt) · [Browse individual PNGs](design/Screens)

## Build order

1. **Prove the export path.** Start with [the Android build](https://github.com/devzahirul/rakho-android/issues/1) and the [numbered fixture](https://github.com/devzahirul/rakho-android/issues/2). Compare a normal export to the [interrupted case](https://github.com/devzahirul/rakho-android/issues/4).
2. **Build the local editor.** Make drafts, relinking, cuts, audio, Bangla captions and gallery publishing reliable before enabling recovery.
3. **Enable Rescue selectively.** Detect unsupported inputs, keep verified progress and ask before substituting a compatibility copy. Preserve a standard render path.
4. **Gate release on evidence.** Check actual output integrity, creator usability, privacy and rollout readiness. Record a dated go or hold decision.

| Document | What it covers |
| --- | --- |
| [Screen specification](docs/screen-spec.md) | Action and error behavior for all 24 screens, design tokens, accessibility and localization |
| [Engineering guide](docs/engineering.md) | Proposed Kotlin and Compose boundaries, Room data, Media3 limits, durable sections and safe publication |
| [QA and Play release](docs/quality-and-release.md) | Failure injection, physical devices, beta thresholds, signing, Play review and incident response |
| [Issue roadmap](docs/roadmap.md) | Work order, dependencies and GitHub links |
| [Contributing](CONTRIBUTING.md) | Design checks, proposed implementation workflow and review evidence |

## Verify the design

Run `node tools/verify.cjs` with Node 24. It checks the screen files, offline navigation targets, documentation links and download manifest using built-in modules. See [Contributing](CONTRIBUTING.md) for regeneration.
