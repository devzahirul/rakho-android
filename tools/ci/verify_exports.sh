#!/usr/bin/env bash
# Checks every exported frame, join and click that emulator_export.sh pulled into evidence/.
# Usage: E2E_PART=<1|2> tools/ci/verify_exports.sh   (without E2E_PART: every part's exports)
# Each check runs when the test that writes its file is in this part.
set -euo pipefail
classes=$(python3 tools/ci/device_tests.py classes ${E2E_PART:+"$E2E_PART"})
runs() { [[ ",$classes," == *",app.rakho.$1,"* ]]; }
GITHUB_STEP_SUMMARY=${GITHUB_STEP_SUMMARY:-/dev/null}

status=0
if runs ExportEndToEndTest; then
  for f in evidence/standard-*.mp4 evidence/rescued.mp4; do
    python tools/fixture/verify.py "$f" --json "${f%.mp4}.json" > "${f%.mp4}.txt" || status=1
    tee -a "$GITHUB_STEP_SUMMARY" < "${f%.mp4}.txt"
  done
fi
if runs PortraitQualityExportTest; then
  # The sheet's real qualities, checked at the size they display (issue #47).
  for q in 720p 1080p; do
    f=evidence/portrait-$q.mp4
    python tools/fixture/verify.py "$f" --profile "$q-avc" --json "${f%.mp4}.json" > "${f%.mp4}.txt" || status=1
    tee -a "$GITHUB_STEP_SUMMARY" < "${f%.mp4}.txt"
  done
fi
if runs OrientationMatrixExportTest; then
  # Every source orientation and shape in every canvas (issue #68).
  # Written to a file first: without pipefail, "| tee" would hide the checker's exit status.
  python tools/fixture/orientation.py check-manifest evidence/orientation.json > evidence/orientation.txt || status=1
  tee -a "$GITHUB_STEP_SUMMARY" < evidence/orientation.txt
fi
if runs HdrExportTest; then
  # HDR (issue #65). Where the device converted it: 8-bit, not tagged HDR, far from the
  # washed-out picture. Where it can't, HdrExportTest asserted the early, clear failure.
  if head -1 evidence/hdr-result.txt | grep -qx converted; then
    python tools/fixture/hdr_check.py check evidence/hdr-export.mp4 --source fixtures/e2e/hdr-hlg.mp4 > evidence/hdr.txt || status=1
  else
    { echo "HDR: this emulator can't convert HDR; the export stopped before rendering:"; cat evidence/hdr-result.txt; } > evidence/hdr.txt
  fi
  tee -a "$GITHUB_STEP_SUMMARY" < evidence/hdr.txt
fi
if runs AudioEdgeExportTest; then
  # Five audio formats in one export (issue #66): a click within one frame of every flash,
  # and silence while clip 3 (no audio track, 15-24 s) plays.
  python tools/fixture/verify.py evidence/audio-edges.mp4 --silent 15:24 --json evidence/audio-edges.json > evidence/audio-edges.txt || status=1
  tee -a "$GITHUB_STEP_SUMMARY" < evidence/audio-edges.txt
fi
if runs SmallerFileExportTest; then
  # Smaller file (issue #87): HEVC at the same size, every frame checked, and its video
  # within the half bitrate that makes the file smaller.
  # Android 10 has no HEVC encoder: SmallerFileExportTest asserted the switch is disabled.
  # From Android 11 the platform ships one, so the export must have run.
  if head -1 evidence/smaller-result.txt | grep -qx unsupported; then
    echo "Smaller file: no HEVC encoder on API $(cat evidence/sdk.txt); the switch is disabled." | tee -a "$GITHUB_STEP_SUMMARY"
    if [ "$(cat evidence/sdk.txt)" -ge 30 ]; then echo "::error::API 30+ should have an HEVC encoder"; status=1; fi
  else
    read -r hevc_id _ < <(sed -n 2p evidence/smaller-result.txt)
    read -r avc_id _ < <(sed -n 3p evidence/smaller-result.txt)
    for pair in "smaller-hevc:$hevc_id" "smaller-avc:$avc_id"; do
      f=evidence/${pair%%:*}.mp4 id=${pair#*:}
      python tools/fixture/verify.py "$f" --profile "${id%%-*}-${id##*-}" --json "${f%.mp4}.json" > "${f%.mp4}.txt" || status=1
      tee -a "$GITHUB_STEP_SUMMARY" < "${f%.mp4}.txt"
    done
    # The size promise is the bitrate: camera video fills whatever it is given, so the HEVC
    # video must stay within its requested (half) bitrate. The fixture's simple picture needs
    # less than either target, so an H.264-vs-HEVC size race here would measure the
    # emulator's software encoders, not the setting; it is reported, not gated.
    read -r _ hevc_target < <(sed -n 2p evidence/smaller-result.txt)
    hevc_video=$(ffprobe -v error -select_streams v:0 -show_entries stream=bit_rate -of csv=p=0 evidence/smaller-hevc.mp4)
    avc_video=$(ffprobe -v error -select_streams v:0 -show_entries stream=bit_rate -of csv=p=0 evidence/smaller-avc.mp4)
    echo "Smaller file at $(head -1 evidence/smaller-result.txt): HEVC video $((hevc_video / 1000)) kbps (asked $((hevc_target / 1000))), H.264 video $((avc_video / 1000)) kbps" | tee -a "$GITHUB_STEP_SUMMARY"
    if [ "$hevc_video" -gt $((hevc_target * 115 / 100)) ]; then echo "::error::HEVC video exceeds its requested bitrate by more than 15%"; status=1; fi
  fi
fi
# Automatic captions on this emulator (issue #107): recognised words, or why not.
if runs VoskSpeechDeviceTest; then
  {
    echo "### Speech recognition"; cat evidence/speech-result.txt 2>/dev/null || echo "no result"
    echo "### Offline speech recognition (Vosk)"; cat evidence/vosk-result.txt 2>/dev/null || echo "no result"
  } >> "$GITHUB_STEP_SUMMARY"
fi
if runs BanglaSpeechDeviceTest; then
  { echo "### Offline Bangla speech recognition"; cat evidence/bangla-result.txt 2>/dev/null || echo "no result"; } >> "$GITHUB_STEP_SUMMARY"
fi
if runs ExportEndToEndTest; then cat evidence/rescue.json >> "$GITHUB_STEP_SUMMARY"; fi
exit $status
