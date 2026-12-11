# Rakho quality and Play release guide

Rakho is at the design stage. This guide defines proposed acceptance tests for the Android implementation. No device tests, Play approvals or production performance results are claimed. Numerical gates below are team targets unless explicitly linked to a Play requirement.

## 1. Establish the release candidate

Pin the source commit, Gradle wrapper, JDK, dependencies and fixture checksums. Record the version code, signed bundle SHA-256, supported Android versions, codecs and export profiles. Test both a clean install and an upgrade with existing drafts and a paused export. Keep recovery unavailable for unverified combinations and offer a clean export when safe.

| When | Checks to implement | Required evidence |
| --- | --- | --- |
| Every pull request | Lint, unit tests for cut boundaries and checkpoint reuse, draft migrations, temporary file cleanup, permission loss, and an emulator smoke test from import through save | CI results and a reproducible failure case for each fixed bug |
| Nightly | Decode exported fixtures, inject failures, check process restarts and compare captions with approved English and Bangla renders | Timing report, segment reuse counts and redacted screenshots |
| Release candidate | Build once from a clean checkout, test the signed candidate through Play internal testing and run the physical-device matrix | Bundle digest, device results, open defects, reviewer and dated decision |

Keep upload keys in a restricted signing environment. Pull request jobs should never receive publishing credentials. Store deobfuscation mappings and native symbols privately by version. Follow [Android app signing guidance](https://developer.android.com/studio/publish/app-signing).

## 2. Prove Export Rescue on a real phone

Use synthetic, redistributable footage with burned-in frame numbers, a one-frame flash and a matching audio click at each whole second and on the last frame. Assemble five clips lasting 7, 8, 9, 8 and 8 seconds. Add a continuous music track and timed Bangla captions. Use 30 fps, SDR, 48 kHz audio and a portrait 1080 × 1920 H.264/AAC MP4 output. Use a supported 4K HEVC source for clip 5 on capable devices. Maintain a second fixture with all H.264 inputs. Keep visual effects local to each clip in this test.

1. Export once without interruption. Keep the decoded reference, source checksums and timing report. Use the same clip-5 compatibility copy in the reference when comparing a repaired run.
2. In a test harness, fail clip 5 at timeline second 34, frame index 1,020. Use the production render engine with a controlled failure at its input boundary. Verify that no injection mechanism ships in the release build.
3. Confirm that screens 15–17 report the failure at 00:34 and eight verified four-second segments covering 00:00–00:32. The saved proportion is 80%. No partial result should appear in the gallery.
4. Kill the process, reopen the draft and preview the compatibility copy. Decline once and check that the original still opens. Then accept the copy and resume.
5. Require unchanged manifest entries for video segments 1–8 and no second render of those segments. Only seconds 32–40 need video rendering in this fixture. The audio mix, final assembly and verification still cover the full timeline.
6. Decode the entire result. Require 1,200 sequential frame markers, increasing presentation timestamps, duration within one frame of 40 seconds, and flash-to-click offset no greater than one frame at every join and the final frame after accounting for audio priming. Seek across each join in two players. Confirm one playable gallery item, unchanged source checksums and successful cleanup.

Repeat the reference and recovery pair three times per supported device/profile. For the signed build, interrupt an actual longer export and verify reopening, successful playback and cleanup without relying on test hooks.

## 3. Exercise failure paths

| Scenario | Expected behavior |
| --- | --- |
| Kill during a segment, during checkpoint commit or during final assembly | Resume only validated work. Discard torn files. Never publish a duplicate or partial video. |
| Edit a caption at second 11, add a crossfade over second 32 or change the output profile | Invalidate every affected segment, including neighboring frames or audio. Rebuild the whole output if safe reuse cannot be proved. |
| Corrupt a saved segment, revoke source access or relink the wrong clip | Detect the mismatch. Explain the affected range. Request the original or rebuild safely. Never substitute an unverified file silently. |
| Exhaust storage after preflight, cancel midway or press Resume repeatedly | Preserve the draft, explain the next action and keep at most one active job. Never delete user media to recover space. |
| Try unsupported HDR, variable frame rate, speed changes or a missing decoder | Show the actual support limit before export where detectable. Offer a supported alternative with any quality loss disclosed. |

## 4. Cover devices, language and privacy

- Use at least four physical phones across three manufacturers and two chipset families. Include the minimum supported Android version, a 3–4 GB RAM phone, a midrange phone and the newest supported Android version. Capture OS build, RAM tier, codec implementation, free space and thermal state. Emulators supplement this matrix.
- Run a ten-minute project offline, with the screen locked, after a background transition and after reboot. Check the draft and export queue on reopening. Track peak temporary storage, render time, memory and median and p95 export duration against the previous candidate on the same device.
- Test Bangla text such as **পুরান ঢাকার আকাশে**, **দৃষ্টান্ত**, and mixed **ঢাকা 1080p**. Check shaping, wrapping, glyphs, timing and safe areas in preview and decoded output. Test a narrow display, 200% system text, TalkBack, focus order and non-color status cues. Require a Bangla reader to review the exported frames.
- Exercise all core paths offline. Inspect outbound requests, log output, backups and crash reports. Exclude media, captions, thumbnails, paths, content URIs and project names from diagnostics. Test draft deletion and expired cache cleanup. Verify that original files and separately saved exports survive.

## 5. Decide whether to ship

**Hold the release** if any required test is missing, any supported recovery run fails, or a defect can destroy a draft, disclose private data, corrupt a file, charge unexpectedly or block a core editing task. File a reproducible issue and retest the same case on the fixed candidate.

Run a closed beta with creators using their own phones. Include at least 100 eligible export attempts and 20 controlled interruptions on the candidate. Count one export per initiated job, including failures and timeouts. Exclude only explicit user cancellations and report them separately. Count retries within the original job. Require at least 98% playable completions and all 20 controlled recoveries to pass. Report raw counts by device. Treat the sample as a pilot. It cannot establish reliability for every Android device.

Before submission, verify [target API requirements](https://developer.android.com/google/play/requirements/target-sdk), [account-specific testing and production access](https://support.google.com/googleplay/android-developer/answer/14151465), and [Data safety and privacy disclosures](https://support.google.com/googleplay/android-developer/answer/10787469) against the shipping SDKs and permissions. Use screenshots of working features and disclose recovery limitations. The product pilot and Play eligibility checks are independent.

**First release.** Use internal and closed tracks before production. Google Play limits [staged rollouts](https://support.google.com/googleplay/android-developer/answer/6346149) to updates.

**Updates.** Proposed rollout steps are 5%, 20%, 50% and 100%. Wait at least 48 hours and review at least 100 eligible jobs per step before expanding. Use consented aggregate reports or a supervised opt-in cohort. Hold if evidence is sparse, completion falls below 98%, or a new reproducible crash or application-not-responding issue blocks export. Check [Android vitals](https://developer.android.com/google/play/vitals) by device and release separately from job-based metrics.

**Incident response.** Halt the update, assign an incident owner and preserve redacted diagnostics. A halt leaves affected installations on their current version. Ship a tested higher-version fix that can read affected drafts. Re-run the failed fixture and migration tests before resuming distribution.

Record the build digest, test counts, blocked cases, evidence links, rollout stage, decision, reviewer and next review time in the release issue. Never post private media or raw user logs.
