# Export Rescue: protocol proof

**Status: proven on a workstation with ffmpeg, and end to end on Android 10 and Android 16 emulators with the production app code. Not yet proven on physical phones.** This page records what [tools/fixture/rescue_proof.py](../tools/fixture/rescue_proof.py) demonstrates for issue [#4](https://github.com/jowelAIUB/rakho-android/issues/4). It does not replace the physical-device runs that [#3](https://github.com/jowelAIUB/rakho-android/issues/3), #4 and [#18](https://github.com/jowelAIUB/rakho-android/issues/18) require. Recovery stays disabled in the app until device evidence exists.

## What the proof does

The script applies the protocol from the [engineering guide](engineering.md#export-rescue-implementation) to the [Dhaka Diaries fixture](../tools/fixture/README.md).

1. Plan ten 120-frame video sections on the 30 fps project clock. Each section has a dependency digest covering the renderer version, output profile, encoder settings, section range, and the SHA-256 and trim of every contributing source.
2. Decode the inputs and pipe raw frames to a separate encoder process, the same structure as a decoder feeding an encoder surface.
3. Write each section to a hidden temporary file, `fsync` it, then verify markers, a sync frame at the start and timestamps. Hash it, rename it into place, sync the directory and replace the manifest atomically.
4. Inject a decoder failure at input frame 1,020 and `SIGKILL` the encoder, leaving a torn file as a process death would.
5. Restart from disk only. Reconciliation deletes files missing from the manifest, re-hashes every committed section and rejects any whose digest differs from the new plan.
6. Optionally replace clip 5 with a job-only 1080p H.264 compatibility copy. Only sections that read clip 5 change digest.
7. Render the remaining sections and the full audio mix once, with every clip trimmed to its exact sample count. Confirm that every section has the same codec configuration, then remux the samples into one MP4. Bytes are never appended.
8. Verify the result with the fixture verifier. Confirm that the reused section files are byte-identical and that the sources are unchanged.

## Results

Run on 2026-12-12 with ffmpeg 6.1.1 and libx264, using the 1080 × 1920 fixture r1 on a 4-core Linux container.

| Measure | AVC inputs | Clip 5 as 4K HEVC with compatibility copy |
| --- | --- | --- |
| Failure | Section 9 (frames 960–1,079) at frame 1,020 | Same |
| Torn writes removed after restart | 1 | 1 |
| Sections reused without re-encoding | 8 (frames 0–959, 32 s) | 8 |
| Frames rendered on resume | 240 | 240 |
| Final frames decoded in order | 1,200 of 1,200 | 1,200 of 1,200 |
| Video and audio duration | 40.000 s and 40.000 s | 40.000 s and 40.000 s |
| Flash-to-click offset across 41 markers | −1.6 to +0.04 ms | −1.6 to +0.04 ms |
| Time for first attempt, resumed video, audio mix and remux | 15.4 s, 3.5 s, 2.0 s and 0.25 s | 16.3 s, 5.3 s, 2.1 s and 0.27 s |

Full reports: [AVC](evidence/host-rescue-proof-avc.json) · [HEVC with copy](evidence/host-rescue-proof-hevc.json) · [ffmpeg reference export](evidence/fixture-reference-1080p.json).

The regression tests in [test_fixture.py](../tools/fixture/test_fixture.py) also prove these negative cases:

- A section with one flipped byte fails its checksum and is not reused.
- Relinking clip 1 invalidates sections 1–2 only.
- Changing the encoder settings invalidates every section.
- A section with the wrong frames is never committed.
- Mismatched codec configuration stops assembly and requires a full render.

## Android emulator results

CI job **End-to-end export on emulator**, run on 2026-12-13 for commit `cc1af88`. The job runs [ExportEndToEndTest](../app/src/androidTest/kotlin/app/rakho/ExportEndToEndTest.kt) with the production `ExportCoordinator`, Media3 Transformer, the emulator's own codecs and MediaStore. It uses the 360 × 640 fixture, then pulls both published videos off the device and decodes them with `verify.py`.

| Measure | Android 10 (API 29) | Android 16 (API 36) |
| --- | --- | --- |
| AAC encoder | `OMX.google.aac.encoder` | `c2.android.aac.encoder` |
| Rescue run | Failure injected at input frame 1,020. The job reported frame 1,020 with eight sections (960 frames) verified. One resume completed it | Same |
| Standard and rescued exports | Both pass | Both pass |
| Frames decoded in order | 1,200 of 1,200, none duplicated, dropped or reordered | Same |
| Video duration | 40.000 s | 40.000 s |
| Flash-to-click offset across 41 markers | −0.48 to +0.02 ms | −0.48 to +0.02 ms |
| Output | 360 × 640 H.264, upright, no rotation flag | Same |

Getting there surfaced three platform behaviours, each now handled in code and covered by tests:

- **Portrait encoding.** Transformer encodes portrait output as landscape plus a rotation flag by default. The first emulator run produced `section 0: size 640x360`. Portrait encoding is now enabled.
- **AAC priming varies by encoder.** Before correction, audio was late by a constant 42.6 ms on Android 10 and 9.3 ms on Android 16. Media3 assumes 1,600 priming samples, and only for `c2.android.aac.encoder`, but both encoders add 2,048. The app now measures each device's encoder once by encoding a click and decoding it back. See [AacPriming.kt](../media/src/main/kotlin/app/rakho/media/AacPriming.kt).
- **Stale pictures where clips meet.** In about 1 in 5 runs, a composition holding two clips back to back showed the previous frame's picture one or two frames before the cut: frames 208 and 448 in a rescued export, and frame 209 in a standard export. Frame counts and timestamps stayed correct, so no check on a phone could detect it. No run of a single-clip composition showed it. Every export, standard or rescue, now renders single-clip sections that never cross a cut and remuxes them. The one-pass render remains only as the fallback when sections cannot be joined safely. CI exports the standard path three times per emulator to keep measuring this.
- **Timestamp jitter.** Pipeline timestamps can land a microsecond before a frame boundary. Frames are now mapped to the nearest frame, which also keeps captions on their exact frames.

## Findings that shape the Android implementation

- **Trim to exact sample counts.** The first reference render concatenated clips without trimming. AAC padding at each clip end shifted the timeline, duplicated a frame at the first join and left the audio 213 ms short. The verifier caught it. Android rendering must clip every input to integer frame and sample boundaries on the project clock.
- **Render audio once.** Audio rendered per section would add encoder priming and padding at every join. The proof renders one continuous mix. The final timing error stays below 2 ms.
- **Force aligned sync frames.** Sections use a fixed GOP equal to the section length, with scene-cut keyframes and open GOPs disabled. On Android, request a key frame at each section start and verify the first sample is a sync sample before committing.
- **Codec configuration is a gate.** The same encoder settings produced identical parameter sets for every section here. Hardware encoders may vary them between sessions. Compare the parameter sets before remuxing and fall back to a full render if any differ.

## Not proven yet

- Hardware encoders on physical phones: their parameter-set stability, priming delays and performance. Emulators use software codecs.
- Process death on a phone, storage pressure, foreground-service limits and thermal throttling.
- Captions and effects crossing a section boundary. The digest has a slot for them but the proof renders none.

These require the device runs in [quality-and-release.md](quality-and-release.md#2-prove-export-rescue-on-a-real-phone).
