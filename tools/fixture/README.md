# Dhaka Diaries reference fixture

A redistributable, fully synthetic 40-second project for testing exports and Export Rescue. Issue [#2](https://github.com/jowelAIUB/rakho-android/issues/2).

| Item | Value |
| --- | --- |
| Clips | Five clips lasting 7, 8, 9, 8 and 8 seconds (210, 240, 270, 240 and 240 frames) |
| Video | 1080 × 1920, 30 fps, SDR BT.709, H.264 High. Optional clip 5 at 2160 × 3840 HEVC Main |
| Audio | 48 kHz AAC per clip and a 40-second music bed (`music.m4a`) |
| Markers | Timeline index barcode with checksum, large counter, flash and 6 kHz click on every whole second and the final frame |
| Text | Bangla and mixed-script titles drawn with Noto Sans Bengali and shaped by HarfBuzz through Pillow and raqm |
| Captions | `project.json` lists timed Bangla captions for the app to render. They are not burned into the sources |

## Generate

Requires ffmpeg with libx264 and libx265, Python 3.11 or later, and the packages in [requirements.txt](requirements.txt). Pillow must be built with raqm. ffmpeg 6.1 `drawtext` breaks conjuncts such as ন্ত, so the frames are drawn in Python and ffmpeg only encodes them.

```sh
python3 tools/fixture/generate.py --out fixtures/dhaka-diaries
python3 tools/fixture/generate.py --out fixtures/dhaka-diaries-hevc --hevc-last-clip
```

Each output folder contains the clips, `music.m4a`, `project.json`, `reference.mp4` (an uninterrupted export made by ffmpeg), `manifest.json` and `SHA256SUMS`. Output is byte-identical between runs with the same ffmpeg build. [SHA256SUMS-r1.txt](SHA256SUMS-r1.txt) records the checksums from ffmpeg 6.1.1 (Ubuntu 24.04). Other builds produce different bytes but the same decoded markers, so the verifier is the authority.

## Verify an export

```sh
python3 tools/fixture/verify.py export.mp4 --profile 1080p-avc --json report.json
```

The verifier decodes every frame and checks:

- one readable barcode per frame, in order from 0 to 1,199, with no duplicate, drop or reorder;
- constant 1/30 s timestamp steps starting at zero;
- video and audio durations within one frame of 40 seconds;
- a flash exactly on each whole second and on frame 1,199, with each matched by a click within one frame (33⅓ ms) and no stray clicks;
- the codec, size, frame rate and audio format of the selected profile.

Use `--start`, `--frames` and `--no-audio` to check a single video section, for example `--start 960 --frames 120 --no-audio`. If a muxer omits the AAC edit list, `--audio-priming-samples` compensates and the report records the value used. Exit status is 0 for pass, 1 for a failed check and 2 for an unreadable file.

## Self-tests

```sh
python3 -m unittest discover -s tools/fixture -v
```

The tests build a 270 × 480 fixture and confirm that the verifier:

- accepts the reference and every source clip;
- rejects a duplicated frame, a dropped frame, a swapped pair, audio drift of 50 ms, a truncated ending and a profile mismatch;
- accepts drift of 20 ms, which is within one frame.

They also run the [rescue proof](../../docs/export-rescue-proof.md) and its failure cases.

## Changing the fixture

Increase `FIXTURE_REVISION` in [fixture_spec.py](fixture_spec.py) whenever frames, markers or audio change. Regenerate both variants, replace `SHA256SUMS-r1.txt` with a new revision file and note the change in the pull request. Exported files are excluded from Git by `.gitignore`.
