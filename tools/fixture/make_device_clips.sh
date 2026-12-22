#!/usr/bin/env bash
# The extra clips the device tests need beside the generated fixture: variable frame rate, 60 fps,
# orientations, speech, HDR and audio formats. Used by every workflow that runs
# tools/ci/emulator_export.sh; without them those tests skip and assert_tests_ran.py fails the job.
# Usage: tools/fixture/make_device_clips.sh <fixture dir made by generate.py>
set -euo pipefail
dir=$1
# A clip at a variable frame rate, as phone cameras record: every 29th frame is missing
# and the rest keep their real times (289 pictures in 10 s). Issue #52.
ffmpeg -v error -y -f lavfi -i testsrc2=size=360x640:rate=30:duration=10 -f lavfi -i sine=frequency=440:duration=10 \
  -vf "select='not(eq(mod(n\,29)\,7))'" -fps_mode vfr -c:v libx264 -preset veryfast -pix_fmt yuv420p -bf 0 \
  -c:a aac -shortest "$dir"/vfr.mp4
# 60 fps, as many phones record (issue #54): 360 pictures in 6 s.
ffmpeg -v error -y -f lavfi -i testsrc2=size=360x640:rate=60:duration=6 -f lavfi -i sine=frequency=330:duration=6 \
  -c:v libx264 -preset veryfast -pix_fmt yuv420p -bf 0 -c:a aac -shortest "$dir"/fps60.mp4
# Orientation and shape sources (issue #68): quadrants as displayed; r90/r270 store
# landscape pixels plus a rotation tag, as phone cameras record portrait video.
for spec in 640x360:0 480x360:0 360x360:0 360x640:0 360x640:90 360x640:270 640x360:180; do
  python tools/fixture/orientation.py make "$dir/orient-${spec%%:*}-r${spec##*:}.mp4" --size "${spec%%:*}" --rotation "${spec##*:}" --seconds 1
done
# Spoken English for automatic captions (issue #107), synthesised by ffmpeg's flite.
# Skipped where this ffmpeg has no flite; the device test then says so.
ffmpeg -v error -y -f lavfi -i "flite=text='Good morning. Welcome to Dhaka. Thank you very much.':voice=slt" \
  -ar 16000 -ac 1 -c:a aac "$dir"/speech.m4a || echo "flite unavailable: no speech fixture"
# An HLG HDR clip, 10-bit HEVC BT.2020 (issue #65).
python tools/fixture/hdr_check.py make "$dir"/hdr-hlg.mp4 --size 360x640 --seconds 2
# The fixture clips' audio as phones deliver it: mono 44.1 kHz, 5.1, none, 44.1 kHz (issue #66).
bash tools/fixture/make_audio_edges.sh "$dir" "$dir"
