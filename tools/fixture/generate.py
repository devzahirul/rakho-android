#!/usr/bin/env python3
"""Generate the synthetic Dhaka Diaries fixture.

Outputs five numbered clips, a music track, a project description with Bangla
captions, an ffmpeg reference render of the uninterrupted export and a manifest
with SHA-256 checksums. Every frame carries a barcode with its timeline index, a
human-readable counter and, on each whole second and the final frame, a white
flash matched by a 6 kHz click in the clip audio.

Frames are drawn with Pillow using the raqm layout engine so Bengali conjuncts
are shaped correctly. ffmpeg 6.1 drawtext does not form conjuncts such as ন্ত.

Usage:
  python3 tools/fixture/generate.py --out fixtures/dhaka-diaries
  python3 tools/fixture/generate.py --out /tmp/small --width 270 --height 480
  python3 tools/fixture/generate.py --out fixtures/dhaka-diaries-hevc --hevc-last-clip
"""

from __future__ import annotations

import argparse
import hashlib
import json
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont, features

sys.path.insert(0, str(Path(__file__).resolve().parent))
import fixture_spec as S  # noqa: E402

REPO = Path(__file__).resolve().parents[2]
FONT_LATIN = REPO / "design/Source/art/Manrope.ttf"
FONT_BANGLA = REPO / "design/Source/art/Bangla.ttf"

# x264 is deterministic for a fixed build, preset and thread count.
X264 = ["-c:v", "libx264", "-preset", "medium", "-crf", "18", "-g", "30", "-bf", "2",
        "-threads", "4", "-profile:v", "high", "-pix_fmt", "yuv420p"]
X265 = ["-c:v", "libx265", "-preset", "fast", "-crf", "20", "-g", "30", "-tag:v", "hvc1",
        "-x265-params", "log-level=error:pools=4:frame-threads=1", "-pix_fmt", "yuv420p"]
COLOR_TAGS = ["-color_primaries", "bt709", "-color_trc", "bt709", "-colorspace", "bt709",
              "-color_range", "tv"]
AAC = ["-c:a", "aac", "-b:a", "128k", "-ar", str(S.SAMPLE_RATE), "-ac", "2"]
BITEXACT = ["-map_metadata", "-1", "-fflags", "+bitexact", "-flags:v", "+bitexact",
            "-flags:a", "+bitexact"]


def ffmpeg(*args: str) -> None:
    subprocess.run(["ffmpeg", "-v", "error", "-y", *args], check=True)


def ffmpeg_version() -> str:
    out = subprocess.run(["ffmpeg", "-version"], check=True, capture_output=True, text=True)
    return out.stdout.splitlines()[0]


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def font(path: Path, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(str(path), size, layout_engine=ImageFont.Layout.RAQM)


class FramePainter:
    """Draws one clip's frames. Static artwork is rendered once per clip."""

    def __init__(self, clip: int, width: int, height: int):
        self.w, self.h = width, height
        self.clip = clip
        self.start = S.CLIP_START_FRAMES[clip]
        self.frames = S.CLIP_FRAMES[clip]

        base = Image.new("RGB", (width, height), S.CLIP_COLORS[clip])
        draw = ImageDraw.Draw(base)
        title = font(FONT_BANGLA, max(12, width // 14))
        label = font(FONT_LATIN, max(10, width // 24))
        draw.text((width * 0.08, height * 0.62), S.CLIP_TITLES[clip], font=title, fill=(247, 248, 249))
        draw.text((width * 0.08, height * 0.70),
                  f"Clip {clip + 1} · {S.CLIP_SECONDS[clip]} s · fixture r{S.FIXTURE_REVISION}",
                  font=label, fill=(170, 172, 182))
        # Black backing behind the barcode and flash patch so both read as 0 when idle.
        # Cell edges come from fractional positions so rounding never accumulates across cells.
        self.cell_x = [round(width * (S.BARCODE_X + b * S.CELL_W)) for b in range(S.CELLS + 1)]
        self.by = round(height * S.BARCODE_Y)
        self.by1 = self.by + round(width * S.CELL_W)
        pad = max(1, round(width * S.CELL_W / 4))
        draw.rectangle([self.cell_x[0] - pad, self.by - pad, self.cell_x[-1] + pad - 1, self.by1 + pad - 1], fill=0)
        self.flash = (round(width * S.FLASH_X), round(height * S.FLASH_Y),
                      round(width * (S.FLASH_X + S.FLASH_W)), round(height * (S.FLASH_Y + S.FLASH_H)))
        draw.rectangle([self.flash[0], self.flash[1], self.flash[2] - 1, self.flash[3] - 1], fill=0)
        self.base = np.asarray(base, dtype=np.uint8).copy()

        # Pre-rendered digit glyphs for the large counter.
        digit_font = font(FONT_LATIN, max(16, width // 5))
        self.digit_w = max(digit_font.getbbox(str(d))[2] for d in range(10)) + 2
        self.digit_h = digit_font.getbbox("0123456789")[3] + 4
        self.digits = []
        for d in range(10):
            g = Image.new("L", (self.digit_w, self.digit_h), 0)
            ImageDraw.Draw(g).text((self.digit_w / 2, 0), str(d), font=digit_font, fill=255, anchor="mt")
            self.digits.append(np.asarray(g, dtype=np.float32)[..., None] / 255.0)
        self.counter_y = round(height * 0.40)
        self.counter_x = (width - 4 * self.digit_w) // 2
        self.bar_y = round(height * 0.56)

    def frame(self, local: int) -> bytes:
        index = self.start + local
        img = self.base.copy()
        for b, bit in enumerate(S.encode_bits(index)):
            if bit:
                img[self.by:self.by1, self.cell_x[b]:self.cell_x[b + 1]] = 255
        if S.is_flash_frame(index):
            x0, y0, x1, y1 = self.flash
            img[y0:y1, x0:x1] = 255
        for k, ch in enumerate(f"{index:04d}"):
            x = self.counter_x + k * self.digit_w
            region = img[self.counter_y:self.counter_y + self.digit_h, x:x + self.digit_w].astype(np.float32)
            glyph = self.digits[int(ch)]
            img[self.counter_y:self.counter_y + self.digit_h, x:x + self.digit_w] = (
                region * (1 - glyph) + 210 * glyph).astype(np.uint8)
        # A progress bar gives the encoder real motion and shows position within the clip.
        bar = max(2, self.h // 160)
        filled = round(self.w * 0.84 * (local + 1) / self.frames)
        x0 = round(self.w * 0.08)
        img[self.bar_y:self.bar_y + bar, x0:x0 + filled] = (210, 252, 87)
        return img.tobytes()


def clip_audio(clip: int) -> np.ndarray:
    """Mono float audio: a quiet 150 Hz hum plus a click on every flash frame."""
    n = S.CLIP_FRAMES[clip] * S.SAMPLES_PER_FRAME
    t = np.arange(n) / S.SAMPLE_RATE
    audio = 0.03 * np.sin(2 * np.pi * 150 * t)
    for local in range(S.CLIP_FRAMES[clip]):
        if S.is_flash_frame(S.CLIP_START_FRAMES[clip] + local):
            s = local * S.SAMPLES_PER_FRAME
            k = np.arange(S.CLICK_SAMPLES)
            audio[s:s + S.CLICK_SAMPLES] += S.CLICK_AMPLITUDE * np.sin(2 * np.pi * S.CLICK_HZ * k / S.SAMPLE_RATE)
    return audio


def music_audio() -> np.ndarray:
    """A smooth 40 s pad with no transients, so it cannot be mistaken for a click."""
    t = np.arange(S.TOTAL_FRAMES * S.SAMPLES_PER_FRAME) / S.SAMPLE_RATE
    swell = 0.6 + 0.4 * np.sin(2 * np.pi * 0.25 * t)
    pad = 0.15 * np.sin(2 * np.pi * 220 * t) * swell + 0.10 * np.sin(2 * np.pi * 329.63 * t)
    fade = np.minimum(1.0, np.minimum(t / 0.5, (t[-1] - t) / 0.5))
    return pad * fade


def write_wav(path: Path, mono: np.ndarray) -> None:
    pcm = np.clip(mono, -1, 1)
    stereo = np.repeat((pcm * 32767).astype("<i2")[:, None], 2, axis=1)
    with wave.open(str(path), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(S.SAMPLE_RATE)
        w.writeframes(stereo.tobytes())


def render_clip(clip: int, out: Path, tmp: Path, width: int, height: int, hevc: bool) -> None:
    wav = tmp / f"clip{clip + 1}.wav"
    write_wav(wav, clip_audio(clip))
    painter = FramePainter(clip, width, height)
    video = X265 if hevc else X264
    cmd = ["ffmpeg", "-v", "error", "-y",
           "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{width}x{height}", "-r", str(S.FPS), "-i", "-",
           "-i", str(wav),
           "-vf", "scale=out_color_matrix=bt709:out_range=tv",
           *video, *COLOR_TAGS, *AAC, *BITEXACT, "-movflags", "+faststart", "-shortest", str(out)]
    proc = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    try:
        for local in range(S.CLIP_FRAMES[clip]):
            proc.stdin.write(painter.frame(local))
    finally:
        proc.stdin.close()
    if proc.wait() != 0:
        raise SystemExit(f"ffmpeg failed for clip {clip + 1}")


def render_reference(clips: list[Path], music: Path, out: Path, width: int, height: int) -> None:
    """The uninterrupted export a correct renderer should match: clips in order, music at half gain."""
    inputs = [arg for c in clips for arg in ("-i", str(c))] + ["-i", str(music)]
    # Trim every clip to its exact frame and sample count. Without this, AAC padding at the
    # end of each clip shifts later clips and the concat duplicates a frame at the join.
    norm = ";".join(
        f"[{i}:v]trim=end_frame={S.CLIP_FRAMES[i]},setpts=PTS-STARTPTS,"
        f"scale={width}:{height}:flags=bicubic,setsar=1[v{i}];"
        f"[{i}:a]atrim=end_sample={S.CLIP_FRAMES[i] * S.SAMPLES_PER_FRAME},asetpts=PTS-STARTPTS[a{i}]"
        for i in range(len(clips)))
    pairs = "".join(f"[v{i}][a{i}]" for i in range(len(clips)))
    graph = (f"{norm};{pairs}concat=n={len(clips)}:v=1:a=1[v][a];"
             f"[{len(clips)}:a]volume=0.5[m];[a][m]amix=inputs=2:normalize=0:duration=first[mix]")
    ffmpeg(*inputs, "-filter_complex", graph, "-map", "[v]", "-map", "[mix]",
           *X264, *COLOR_TAGS, *AAC, *BITEXACT, "-movflags", "+faststart", str(out))


def main() -> None:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--out", type=Path, required=True)
    p.add_argument("--width", type=int, default=S.OUTPUT_WIDTH)
    p.add_argument("--height", type=int, default=S.OUTPUT_HEIGHT)
    p.add_argument("--hevc-last-clip", action="store_true",
                   help="encode clip 5 as 2160x3840 HEVC (scaled from the requested size)")
    p.add_argument("--no-reference", action="store_true", help="skip the ffmpeg reference export")
    a = p.parse_args()

    if not features.check("raqm"):
        raise SystemExit("Pillow lacks raqm; Bengali text would not be shaped. Install libraqm.")
    if a.width % 2 or a.height % 2:
        raise SystemExit("width and height must be even")

    a.out.mkdir(parents=True, exist_ok=True)
    tmp = a.out / ".tmp"
    tmp.mkdir(exist_ok=True)
    clips = []
    for clip in range(len(S.CLIP_FRAMES)):
        hevc = a.hevc_last_clip and clip == len(S.CLIP_FRAMES) - 1
        w, h = (a.width * 2, a.height * 2) if hevc else (a.width, a.height)
        name = f"clip{clip + 1}-{'hevc-' + str(h) + 'p' if hevc else 'avc'}.mp4"
        path = a.out / name
        print(f"clip {clip + 1}: {S.CLIP_FRAMES[clip]} frames {w}x{h} -> {name}", flush=True)
        render_clip(clip, path, tmp, w, h, hevc)
        clips.append(path)

    music = a.out / "music.m4a"
    write_wav(tmp / "music.wav", music_audio())
    ffmpeg("-i", str(tmp / "music.wav"), *AAC, *BITEXACT, str(music))

    files = [*clips, music]
    if not a.no_reference:
        ref = a.out / "reference.mp4"
        print("reference export", flush=True)
        render_reference(clips, music, ref, a.width, a.height)
        files.append(ref)

    for f in tmp.iterdir():
        f.unlink()
    tmp.rmdir()

    project = {
        "name": "Dhaka Diaries",
        "fixtureRevision": S.FIXTURE_REVISION,
        "fps": S.FPS,
        "canvas": {"width": a.width, "height": a.height},
        "clips": [{"file": c.name, "frames": n, "startFrame": s}
                  for c, n, s in zip(clips, S.CLIP_FRAMES, S.CLIP_START_FRAMES)],
        "music": {"file": music.name, "gain": 0.5},
        "captions": [dict(c) for c in S.CAPTIONS],
    }
    (a.out / "project.json").write_text(json.dumps(project, ensure_ascii=False, indent=2) + "\n", "utf-8")
    manifest = {
        "fixtureRevision": S.FIXTURE_REVISION,
        "generator": ffmpeg_version(),
        "size": f"{a.width}x{a.height}",
        "hevcLastClip": a.hevc_last_clip,
        "files": {f.name: {"sha256": sha256(f), "bytes": f.stat().st_size} for f in files},
    }
    (a.out / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", "utf-8")
    sums = "".join(f"{v['sha256']}  {k}\n" for k, v in manifest["files"].items())
    (a.out / "SHA256SUMS").write_text(sums, "utf-8")
    print(f"wrote {len(files)} media files to {a.out}")


if __name__ == "__main__":
    main()
