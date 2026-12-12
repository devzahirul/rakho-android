#!/usr/bin/env python3
"""Host-side proof of the Export Rescue protocol on the Dhaka Diaries fixture.

This reproduces, with ffmpeg on a workstation, the algorithm the Android export
coordinator must implement with MediaCodec and MediaMuxer (issue #4):

 1. Plan 120-frame video sections on the 30 fps project clock, each with a
    dependency digest over its sources, trims, profile and renderer version.
 2. Render sections in order. Each is written to a temporary file, synced,
    verified (frame markers, keyframe start, timestamps), hashed, renamed and
    only then recorded in an atomically replaced manifest.
 3. Inject a decoder failure at input frame 1,020 and SIGKILL the encoder,
    leaving a torn temporary file, as a process death would.
 4. "Restart": reconcile the manifest against the files, delete torn writes,
    re-hash every committed section and compare its digest with the new plan.
 5. Optionally swap clip 5 for a job-only compatibility copy. Only sections
    that read clip 5 change digest, so sections 1-8 stay reusable.
 6. Render the remaining 240 frames, render the audio mix once for the whole
    timeline, check that every section shares one codec configuration and
    remux (never byte-append) into the final MP4.
 7. Verify the result against the frame, duration and A/V gates and confirm
    reused sections were not re-encoded.

It does not prove anything about Android encoders; see docs/export-rescue-proof.md.

Usage:
  python3 tools/fixture/rescue_proof.py --fixture fixtures/dhaka-diaries --work /tmp/rescue
  python3 tools/fixture/rescue_proof.py --fixture fixtures/dhaka-diaries-hevc --work /tmp/rescue --compat-copy
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import signal
import subprocess
import sys
import time
from dataclasses import dataclass
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import fixture_spec as S  # noqa: E402
import verify as V  # noqa: E402

RENDERER_VERSION = "host-proof-1"
SECTION_FRAMES = 120
FAIL_AT_FRAME = 1020


def ffmpeg(*args: str) -> None:
    subprocess.run(["ffmpeg", "-v", "error", "-y", *args], check=True)


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def fsync_file(path: Path) -> None:
    fd = os.open(path, os.O_RDONLY)
    try:
        os.fsync(fd)
    finally:
        os.close(fd)


def fsync_dir(path: Path) -> None:
    fd = os.open(path, os.O_RDONLY)
    try:
        os.fsync(fd)
    finally:
        os.close(fd)


def atomic_write_json(path: Path, data: dict) -> None:
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(data, indent=2) + "\n", "utf-8")
    fsync_file(tmp)
    os.replace(tmp, path)
    fsync_dir(path.parent)


@dataclass(frozen=True)
class Profile:
    width: int
    height: int
    fps: int = S.FPS
    codec: str = "h264"
    x264: tuple = ("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-profile:v", "high",
                   "-level", "4.1", "-pix_fmt", "yuv420p", "-bf", "2",
                   "-x264-params", "keyint=120:min-keyint=120:scenecut=0:open-gop=0")

    def key(self) -> dict:
        return {"w": self.width, "h": self.height, "fps": self.fps, "codec": self.codec,
                "encoder": list(self.x264)}


@dataclass(frozen=True)
class Section:
    index: int
    start: int  # inclusive timeline frame
    end: int  # exclusive timeline frame

    @property
    def name(self) -> str:
        return f"section-{self.index:02d}.mp4"


class Plan:
    """Render plan: which source frames feed each section, and a digest of everything that does."""

    def __init__(self, sources: list[Path], source_digests: list[str], profile: Profile):
        self.sources = sources
        self.source_digests = source_digests
        self.profile = profile
        self.sections = [Section(i, a, min(a + SECTION_FRAMES, S.TOTAL_FRAMES))
                         for i, a in enumerate(range(0, S.TOTAL_FRAMES, SECTION_FRAMES))]

    def inputs(self, sec: Section) -> list[tuple[int, int, int]]:
        """(clip, local start frame, local end frame) for clips overlapping a section."""
        out = []
        for clip, (s, n) in enumerate(zip(S.CLIP_START_FRAMES, S.CLIP_FRAMES)):
            a, b = max(sec.start, s), min(sec.end, s + n)
            if a < b:
                out.append((clip, a - s, b - s))
        return out

    def digest(self, sec: Section) -> str:
        deps = {
            "renderer": RENDERER_VERSION,
            "profile": self.profile.key(),
            "range": [sec.start, sec.end],
            "inputs": [{"source": self.source_digests[c], "trim": [a, b]} for c, a, b in self.inputs(sec)],
            # Captions and effects overlapping the section belong here too; the host proof
            # renders none, so the list is empty but the slot exists.
            "overlays": [],
        }
        return hashlib.sha256(json.dumps(deps, sort_keys=True).encode()).hexdigest()


class InjectedFailure(Exception):
    pass


def render_section(plan: Plan, sec: Section, out_tmp: Path, fail_at: int | None) -> None:
    """Decode section inputs to raw frames and pipe them to the encoder, like a
    MediaCodec decoder feeding an encoder surface. Raises InjectedFailure after
    SIGKILLing the encoder when the input reaches fail_at."""
    w, h = plan.profile.width, plan.profile.height
    frame_bytes = w * h * 3 // 2
    enc = subprocess.Popen(
        ["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "yuv420p", "-s", f"{w}x{h}",
         "-r", str(plan.profile.fps), "-i", "-", *plan.profile.x264, "-an", "-f", "mp4", str(out_tmp)],
        stdin=subprocess.PIPE)
    timeline = sec.start
    try:
        for clip, a, b in plan.inputs(sec):
            dec = subprocess.Popen(
                ["ffmpeg", "-v", "error", "-i", str(plan.sources[clip]), "-map", "0:v:0",
                 "-vf", f"trim=start_frame={a}:end_frame={b},setpts=PTS-STARTPTS,"
                        f"scale={w}:{h}:flags=bicubic,format=yuv420p",
                 "-fps_mode", "passthrough", "-f", "rawvideo", "-"], stdout=subprocess.PIPE)
            for _ in range(b - a):
                if fail_at is not None and timeline == fail_at:
                    dec.kill()
                    enc.send_signal(signal.SIGKILL)  # process death mid-write
                    enc.wait()
                    raise InjectedFailure(f"decoder error at input frame {timeline}")
                data = dec.stdout.read(frame_bytes)
                if len(data) != frame_bytes:
                    raise RuntimeError(f"source {clip + 1} ended early at timeline frame {timeline}")
                enc.stdin.write(data)
                timeline += 1
            dec.stdout.close()
            if dec.wait() != 0:
                raise RuntimeError(f"decode failed for clip {clip + 1}")
        enc.stdin.close()
        if enc.wait() != 0:
            raise RuntimeError(f"encode failed for {sec.name}")
    except BrokenPipeError as e:
        raise RuntimeError("encoder exited early") from e


def video_config(path: Path) -> dict:
    out = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_streams", "-show_data",
                          "-of", "json", str(path)], check=True, capture_output=True, text=True)
    st = json.loads(out.stdout)["streams"][0]
    return {k: st.get(k) for k in ("codec_name", "profile", "level", "width", "height", "pix_fmt",
                                   "r_frame_rate", "extradata_hash")} | {
        "extradata": hashlib.sha256(st.get("extradata", "").encode()).hexdigest()}


def first_frame_is_key(path: Path) -> bool:
    out = subprocess.run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-read_intervals", "%+#1",
                          "-show_entries", "packet=flags", "-of", "csv=p=0", str(path)],
                         check=True, capture_output=True, text=True)
    return out.stdout.strip().startswith("K")


class Store:
    """Durable section store: files in sections/, truth in manifest.json."""

    def __init__(self, root: Path):
        self.root = root
        self.dir = root / "sections"
        self.dir.mkdir(parents=True, exist_ok=True)
        self.manifest_path = root / "manifest.json"
        self.manifest = json.loads(self.manifest_path.read_text()) if self.manifest_path.exists() \
            else {"sections": {}}

    def commit(self, plan: Plan, sec: Section, tmp: Path) -> dict:
        fsync_file(tmp)
        report = V.verify(tmp, start=sec.start, count=sec.end - sec.start, timeline_frames=S.TOTAL_FRAMES,
                          check_audio=False, profile=None, priming_samples=0)
        if not report.passed:
            tmp.unlink()
            raise RuntimeError(f"{sec.name} failed verification: {report.failures[:3]}")
        if not first_frame_is_key(tmp):
            tmp.unlink()
            raise RuntimeError(f"{sec.name} does not start with a sync frame")
        entry = {"start": sec.start, "end": sec.end, "digest": plan.digest(sec), "sha256": sha256(tmp),
                 "bytes": tmp.stat().st_size, "config": video_config(tmp)}
        final = self.dir / sec.name
        os.replace(tmp, final)
        fsync_dir(self.dir)
        self.manifest["sections"][str(sec.index)] = entry
        atomic_write_json(self.manifest_path, self.manifest)
        return entry

    def reconcile(self, plan: Plan) -> dict:
        """After a restart: drop torn writes and any entry whose file or dependencies changed."""
        result = {"torn_files_removed": [], "reusable": [], "invalidated": []}
        known = {plan.sections[int(i)].name for i in self.manifest["sections"]}
        for f in sorted(self.dir.iterdir()):
            if f.name not in known:
                result["torn_files_removed"].append(f.name)
                f.unlink()
        for key in sorted(self.manifest["sections"], key=int):
            sec = plan.sections[int(key)]
            entry = self.manifest["sections"][key]
            path = self.dir / sec.name
            reason = None
            if not path.exists():
                reason = "file missing"
            elif sha256(path) != entry["sha256"]:
                reason = "checksum mismatch"
            elif entry["digest"] != plan.digest(sec):
                reason = "dependencies changed"
            if reason:
                result["invalidated"].append({"section": sec.index, "reason": reason})
                del self.manifest["sections"][key]
                path.unlink(missing_ok=True)
            else:
                result["reusable"].append(sec.index)
        atomic_write_json(self.manifest_path, self.manifest)
        return result


def render_audio(sources: list[Path], music: Path, out: Path) -> None:
    """One continuous mix for the whole timeline, trimmed to exact sample counts per clip."""
    inputs = [x for s in sources for x in ("-i", str(s))] + ["-i", str(music)]
    parts = ";".join(f"[{i}:a]atrim=end_sample={n * S.SAMPLES_PER_FRAME},asetpts=PTS-STARTPTS[a{i}]"
                     for i, n in enumerate(S.CLIP_FRAMES))
    cat = "".join(f"[a{i}]" for i in range(len(sources)))
    graph = (f"{parts};{cat}concat=n={len(sources)}:v=0:a=1[a];[{len(sources)}:a]volume=0.5[m];"
             f"[a][m]amix=inputs=2:normalize=0:duration=first[mix]")
    ffmpeg(*inputs, "-filter_complex", graph, "-map", "[mix]", "-c:a", "aac", "-b:a", "128k",
           "-ar", str(S.SAMPLE_RATE), "-ac", "2", str(out))


def assemble(store: Store, plan: Plan, audio: Path, out: Path) -> None:
    configs = {json.dumps(store.manifest["sections"][str(s.index)]["config"], sort_keys=True)
               for s in plan.sections}
    if len(configs) != 1:
        raise RuntimeError("sections use different codec configurations; a full render is required")
    listing = store.root / "concat.txt"
    listing.write_text("".join(f"file '{(store.dir / s.name).resolve().as_posix()}'\n" for s in plan.sections))
    video = store.root / "video.mp4"
    # The concat demuxer rewrites sample timestamps; it does not append file bytes.
    ffmpeg("-f", "concat", "-safe", "0", "-i", str(listing), "-c", "copy", str(video))
    tmp = out.with_suffix(".tmp.mp4")
    ffmpeg("-i", str(video), "-i", str(audio), "-map", "0:v", "-map", "1:a", "-c", "copy",
           "-movflags", "+faststart", str(tmp))
    fsync_file(tmp)
    os.replace(tmp, out)


def make_compat_copy(source: Path, out: Path, profile: Profile) -> None:
    """Job-only compatibility copy of a clip the device cannot decode (e.g. 4K HEVC)."""
    ffmpeg("-i", str(source), "-vf", f"scale={profile.width}:{profile.height}:flags=bicubic",
           "-c:v", "libx264", "-preset", "veryfast", "-crf", "16", "-pix_fmt", "yuv420p",
           "-c:a", "copy", str(out))


def main() -> int:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--fixture", type=Path, required=True)
    p.add_argument("--work", type=Path, required=True)
    p.add_argument("--compat-copy", action="store_true",
                   help="replace clip 5 with a job-only 1080p AVC copy before resuming")
    p.add_argument("--json", type=Path)
    a = p.parse_args()

    project = json.loads((a.fixture / "project.json").read_text("utf-8"))
    sources = [a.fixture / c["file"] for c in project["clips"]]
    music = a.fixture / project["music"]["file"]
    profile = Profile(project["canvas"]["width"], project["canvas"]["height"])
    source_sums_before = {s.name: sha256(s) for s in [*sources, music]}
    a.work.mkdir(parents=True, exist_ok=True)
    result: dict = {"fixture": str(a.fixture.name), "section_frames": SECTION_FRAMES}
    timings: dict = {}

    # ---- First attempt: fails at frame 1020 -----------------------------------------
    plan = Plan(sources, [source_sums_before[s.name] for s in sources], profile)
    store = Store(a.work)
    t0 = time.monotonic()
    failure = None
    for sec in plan.sections:
        tmp = store.dir / f".{sec.name}.part"
        try:
            render_section(plan, sec, tmp, FAIL_AT_FRAME)
        except InjectedFailure as e:
            failure = {"section": sec.index, "frame": FAIL_AT_FRAME, "error": str(e),
                       "torn_file_bytes": tmp.stat().st_size if tmp.exists() else 0}
            break
        store.commit(plan, sec, tmp)
    timings["attempt1_s"] = round(time.monotonic() - t0, 2)
    result["failure"] = failure
    del store  # the process "dies" here; only files and the manifest survive

    # ---- Restart: reconcile -----------------------------------------------------------
    resume_sources = list(sources)
    if a.compat_copy:
        compat = a.work / "compat-clip5-1080p-avc.mp4"
        make_compat_copy(sources[-1], compat, profile)
        resume_sources[-1] = compat
    plan2 = Plan(resume_sources, [sha256(s) for s in resume_sources], profile)
    store = Store(a.work)
    rec = store.reconcile(plan2)
    result["reconcile"] = rec
    reused_sums = {i: store.manifest["sections"][str(i)]["sha256"] for i in rec["reusable"]}
    result["verified_frames_before_resume"] = sum(
        plan2.sections[i].end - plan2.sections[i].start for i in rec["reusable"])

    # ---- Resume -------------------------------------------------------------------------
    t1 = time.monotonic()
    rendered = []
    for sec in plan2.sections:
        if str(sec.index) in store.manifest["sections"]:
            continue
        tmp = store.dir / f".{sec.name}.part"
        render_section(plan2, sec, tmp, None)
        store.commit(plan2, sec, tmp)
        rendered.append(sec.index)
    timings["resume_video_s"] = round(time.monotonic() - t1, 2)
    result["rendered_on_resume"] = rendered
    result["frames_rendered_on_resume"] = sum(plan2.sections[i].end - plan2.sections[i].start for i in rendered)

    t2 = time.monotonic()
    audio = a.work / "mix.m4a"
    render_audio(resume_sources, music, audio)
    timings["audio_s"] = round(time.monotonic() - t2, 2)
    t3 = time.monotonic()
    final = a.work / "rescued.mp4"
    assemble(store, plan2, audio, final)
    timings["assemble_s"] = round(time.monotonic() - t3, 2)

    # ---- Verify ---------------------------------------------------------------------------
    report = V.verify(final, start=0, count=S.TOTAL_FRAMES, timeline_frames=S.TOTAL_FRAMES, check_audio=True,
                      profile=None, priming_samples=0)
    result["final"] = {"passed": report.passed, "failures": report.failures, "metrics": report.metrics}
    not_reencoded = all(sha256(store.dir / plan2.sections[i].name) == s for i, s in reused_sums.items())
    result["reused_sections_unchanged"] = not_reencoded
    result["sources_unchanged"] = {s.name: sha256(s) for s in [*sources, music]} == source_sums_before
    result["timings"] = timings
    ok = (report.passed and not_reencoded and result["sources_unchanged"] and failure is not None
          and failure["section"] == 8 and rec["reusable"] == list(range(8)))
    result["passed"] = ok
    if a.json:
        a.json.write_text(json.dumps(result, indent=2) + "\n", "utf-8")
    print(json.dumps(result, indent=2))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
