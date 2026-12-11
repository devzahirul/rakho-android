# Android delivery roadmap

[Open issues](https://github.com/devzahirul/rakho-android/issues) · [Milestones](https://github.com/devzahirul/rakho-android/milestones) · [Release evidence](quality-and-release.md)

This is the initial dependency map. GitHub tracks current status. P0 marks blockers or risks to saved work. P1 marks a planned launch requirement. P2 marks optional polish. Keep recovery gated until the affected device and profile pass the test matrix.

## M1 · Export feasibility

Establish a reproducible build, synthetic reference media and a physical-device proof of the 34-second failure case. Decide where partial recovery is viable.

| Issue | Work | Priority | Prerequisites |
| --- | --- | --- | --- |
| [#1](https://github.com/devzahirul/rakho-android/issues/1) | Bootstrap the Android app and reproducible PR checks | P0 | Ready |
| [#2](https://github.com/devzahirul/rakho-android/issues/2) | Build the numbered Dhaka Diaries reference fixture | P0 | [#1](https://github.com/devzahirul/rakho-android/issues/1) |
| [#3](https://github.com/devzahirul/rakho-android/issues/3) | Prove a playable 1080p offline export on real hardware | P0 | [#1](https://github.com/devzahirul/rakho-android/issues/1), [#2](https://github.com/devzahirul/rakho-android/issues/2) |
| [#4](https://github.com/devzahirul/rakho-android/issues/4) | Prove restart at 32 seconds after failure at 34 seconds | P0 | [#2](https://github.com/devzahirul/rakho-android/issues/2), [#3](https://github.com/devzahirul/rakho-android/issues/3) |

## M2 · Local editor

Ship a testable local editing flow from import to a working standard MP4, including Bangla captions, history, and source recovery.

| Issue | Work | Priority | Prerequisites |
| --- | --- | --- | --- |
| [#5](https://github.com/devzahirul/rakho-android/issues/5) | Persist immutable drafts, source references and version history | P0 | [#1](https://github.com/devzahirul/rakho-android/issues/1) |
| [#6](https://github.com/devzahirul/rakho-android/issues/6) | Implement Studio, navigation, projects and settings | P1 | [#5](https://github.com/devzahirul/rakho-android/issues/5) |
| [#7](https://github.com/devzahirul/rakho-android/issues/7) | Import ordered clips and relink missing sources safely | P0 | [#5](https://github.com/devzahirul/rakho-android/issues/5) |
| [#8](https://github.com/devzahirul/rakho-android/issues/8) | Implement synchronized playback, trimming, splitting and undo | P0 | [#5](https://github.com/devzahirul/rakho-android/issues/5), [#7](https://github.com/devzahirul/rakho-android/issues/7) |
| [#9](https://github.com/devzahirul/rakho-android/issues/9) | Mix music and extracted audio against the project clock | P1 | [#8](https://github.com/devzahirul/rakho-android/issues/8) |
| [#10](https://github.com/devzahirul/rakho-android/issues/10) | Edit and render Bangla and mixed-script captions | P1 | [#8](https://github.com/devzahirul/rakho-android/issues/8) |
| [#11](https://github.com/devzahirul/rakho-android/issues/11) | Match canvas crop, safe areas and cover selection to export | P1 | [#8](https://github.com/devzahirul/rakho-android/issues/8) |
| [#12](https://github.com/devzahirul/rakho-android/issues/12) | Complete standard export, gallery save and explicit sharing | P0 | [#3](https://github.com/devzahirul/rakho-android/issues/3), [#8](https://github.com/devzahirul/rakho-android/issues/8), [#9](https://github.com/devzahirul/rakho-android/issues/9), [#10](https://github.com/devzahirul/rakho-android/issues/10), [#11](https://github.com/devzahirul/rakho-android/issues/11) |

## M3 · Export Rescue beta

Make interrupted jobs recoverable with verified checkpoints, explicit compatibility fixes, and safe gallery publishing.

| Issue | Work | Priority | Prerequisites |
| --- | --- | --- | --- |
| [#13](https://github.com/devzahirul/rakho-android/issues/13) | Preflight storage, source access, output cost and risky ranges | P0 | [#3](https://github.com/devzahirul/rakho-android/issues/3), [#7](https://github.com/devzahirul/rakho-android/issues/7), [#12](https://github.com/devzahirul/rakho-android/issues/12) |
| [#14](https://github.com/devzahirul/rakho-android/issues/14) | Persist verified sections and invalidate stale render dependencies | P0 | [#4](https://github.com/devzahirul/rakho-android/issues/4), [#5](https://github.com/devzahirul/rakho-android/issues/5), [#13](https://github.com/devzahirul/rakho-android/issues/13) |
| [#15](https://github.com/devzahirul/rakho-android/issues/15) | Identify the failing interval and preview a reversible repair | P0 | [#13](https://github.com/devzahirul/rakho-android/issues/13), [#14](https://github.com/devzahirul/rakho-android/issues/14) |
| [#16](https://github.com/devzahirul/rakho-android/issues/16) | Resume, assemble and verify interrupted exports exactly once | P0 | [#12](https://github.com/devzahirul/rakho-android/issues/12), [#14](https://github.com/devzahirul/rakho-android/issues/14), [#15](https://github.com/devzahirul/rakho-android/issues/15) |
| [#17](https://github.com/devzahirul/rakho-android/issues/17) | Handle background execution, pause, cancellation and recovery queue | P1 | [#12](https://github.com/devzahirul/rakho-android/issues/12), [#14](https://github.com/devzahirul/rakho-android/issues/14) |

## M4 · Play readiness

Require evidence from the device matrix, local-language usability tests, privacy checks, and a controlled beta before a production decision.

| Issue | Work | Priority | Prerequisites |
| --- | --- | --- | --- |
| [#18](https://github.com/devzahirul/rakho-android/issues/18) | Run the device matrix and record recovery eligibility | P0 | [#16](https://github.com/devzahirul/rakho-android/issues/16), [#17](https://github.com/devzahirul/rakho-android/issues/17) |
| [#19](https://github.com/devzahirul/rakho-android/issues/19) | Validate Bangla accessibility and creator usability | P1 | [#6](https://github.com/devzahirul/rakho-android/issues/6), [#10](https://github.com/devzahirul/rakho-android/issues/10), [#11](https://github.com/devzahirul/rakho-android/issues/11), [#16](https://github.com/devzahirul/rakho-android/issues/16) |
| [#20](https://github.com/devzahirul/rakho-android/issues/20) | Audit media privacy, backup rules and signed build configuration | P0 | [#6](https://github.com/devzahirul/rakho-android/issues/6), [#7](https://github.com/devzahirul/rakho-android/issues/7), [#12](https://github.com/devzahirul/rakho-android/issues/12), [#17](https://github.com/devzahirul/rakho-android/issues/17) |
| [#21](https://github.com/devzahirul/rakho-android/issues/21) | Record the beta evidence and Google Play go or hold decision | P0 | [#18](https://github.com/devzahirul/rakho-android/issues/18), [#19](https://github.com/devzahirul/rakho-android/issues/19), [#20](https://github.com/devzahirul/rakho-android/issues/20) |

## When a dependency fails

If the device cannot assemble verified sections without timing errors, keep the ordinary export and the draft intact. Record the failing profile in the issue, narrow the capability flag and retest. Update the product wording and store listing before making any recovery claim.
