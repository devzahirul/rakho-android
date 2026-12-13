"""Shared definition of the Dhaka Diaries reference fixture.

The generator burns these markers into synthetic footage and the verifier reads
them back from any decoded export, so both must agree on every constant here.
Marker geometry is expressed as fractions of the frame so the verifier works at
any output resolution, including the small renders used by the self-tests.
"""

FIXTURE_REVISION = 1

FPS = 30
SAMPLE_RATE = 48_000
SAMPLES_PER_FRAME = SAMPLE_RATE // FPS  # 1600, exact at 30 fps
CLIP_SECONDS = (7, 8, 9, 8, 8)
CLIP_FRAMES = tuple(s * FPS for s in CLIP_SECONDS)
TOTAL_FRAMES = sum(CLIP_FRAMES)  # 1200
TOTAL_SECONDS = TOTAL_FRAMES // FPS  # 40
CLIP_START_FRAMES = tuple(sum(CLIP_FRAMES[:i]) for i in range(len(CLIP_FRAMES)))

OUTPUT_WIDTH = 1080
OUTPUT_HEIGHT = 1920

CLIP_TITLES = (
    "পুরান ঢাকার আকাশে",
    "দৃষ্টান্ত",
    "বুড়িগঙ্গা · Buriganga",
    "রিকশা ride",
    "ঢাকা 1080p",
)
# Dark tints keep the background luma well below the barcode threshold.
CLIP_COLORS = ((36, 48, 74), (58, 42, 64), (32, 60, 52), (64, 50, 42), (42, 42, 68))

# Timed captions the app renders on top of the footage (not burned into sources).
CAPTIONS = (
    {"start_frame": 0, "end_frame": 150, "text": "পুরান ঢাকার আকাশে"},
    {"start_frame": 210, "end_frame": 330, "text": "দৃষ্টান্ত"},
    {"start_frame": 330, "end_frame": 450, "text": "ঢাকা 1080p"},
    {"start_frame": 960, "end_frame": 1200, "text": "শেষ দৃশ্য · final shot"},
)

# Barcode: 12 data bits (frame index, least significant bit first), 4 checksum bits.
DATA_BITS = 12
CHECK_BITS = 4
CELLS = DATA_BITS + CHECK_BITS
CELL_W = 1 / 20  # fraction of frame width; cells are square in pixels
BARCODE_X = 2 / 20  # fraction of frame width
BARCODE_Y = 0.03  # fraction of frame height

# Flash patch: white on whole seconds and on the final frame, otherwise black.
FLASH_X, FLASH_W = 0.70, 0.20
FLASH_Y, FLASH_H = 0.075, 0.04

# The verifier only decodes this top band of each frame.
MARKER_BAND = 0.13

CLICK_HZ = 6000
CLICK_SAMPLES = 96  # 2 ms
CLICK_AMPLITUDE = 0.8


def checksum(index: int) -> int:
    return ((index & 0xF) + ((index >> 4) & 0xF) + ((index >> 8) & 0xF)) & 0xF


def encode_bits(index: int) -> list[int]:
    """Bits drawn left to right for a frame index."""
    if not 0 <= index < (1 << DATA_BITS):
        raise ValueError(f"frame index {index} out of range")
    c = checksum(index)
    return [(index >> b) & 1 for b in range(DATA_BITS)] + [(c >> b) & 1 for b in range(CHECK_BITS)]


def decode_bits(bits) -> int | None:
    """Returns the frame index, or None when the checksum does not match."""
    if len(bits) != CELLS:
        return None
    index = sum(int(bits[b]) << b for b in range(DATA_BITS))
    c = sum(int(bits[DATA_BITS + b]) << b for b in range(CHECK_BITS))
    return index if checksum(index) == c else None


def is_flash_frame(index: int, total_frames: int = TOTAL_FRAMES) -> bool:
    """A frame flashes on every whole second of the timeline and on the last frame."""
    return index % FPS == 0 or index == total_frames - 1
