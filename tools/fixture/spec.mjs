// Shared definition of the Dhaka Diaries reference fixture.
//
// The generator burns these markers into synthetic footage and the verifier reads
// them back from any decoded export, so both must agree on every constant here.
// Geometry is expressed as fractions of the frame so the verifier works at any
// output resolution, including the small renders used in self-tests.

export const FIXTURE_REVISION = 1
export const FPS = 30
export const SAMPLE_RATE = 48_000
export const SAMPLES_PER_FRAME = SAMPLE_RATE / FPS // 1600, exact
export const CLIP_SECONDS = [7, 8, 9, 8, 8]
export const CLIP_FRAMES = CLIP_SECONDS.map(s => s * FPS)
export const TOTAL_FRAMES = CLIP_FRAMES.reduce((a, b) => a + b, 0) // 1200
export const TOTAL_SECONDS = TOTAL_FRAMES / FPS // 40

/** First global frame index of each clip on the untrimmed reference timeline. */
export const CLIP_START_FRAMES = CLIP_FRAMES.map((_, i) =>
  CLIP_FRAMES.slice(0, i).reduce((a, b) => a + b, 0))

export const CLIP_TITLES = [
  'পুরান ঢাকার আকাশে',
  'দৃষ্টান্ত',
  'বুড়িগঙ্গা · Buriganga',
  'রিকশা ride',
  'ঢাকা 1080p',
]

/** Dark tints keep the luma of the background well below the barcode threshold. */
export const CLIP_COLORS = ['0x24304a', '0x3a2a40', '0x203c34', '0x40322a', '0x2a2a44']

// Barcode: 12 data bits (frame index, LSB first) and a 4-bit checksum.
export const DATA_BITS = 12
export const CHECK_BITS = 4
export const CELLS = DATA_BITS + CHECK_BITS
export const CELL_W = 1 / 20 // of frame width
export const BARCODE_X = 2 / 20 // of frame width
export const BARCODE_Y = 0.03 // of frame height; cell height equals cell width in pixels

// Flash patch shown on whole seconds and on the final frame, sampled for A/V sync.
export const FLASH_X = 0.70
export const FLASH_W = 0.20
export const FLASH_Y = 0.075
export const FLASH_H = 0.04

/** Fraction of the frame height the verifier needs to decode (barcode and flash). */
export const MARKER_BAND = 0.13

export const CLICK_HZ = 6000
export const CLICK_SAMPLES = 96 // 2 ms

export function checksum(index) {
  return ((index & 0xf) + ((index >> 4) & 0xf) + ((index >> 8) & 0xf)) & 0xf
}

/** Bits drawn left to right for a frame index. */
export function encodeBits(index) {
  if (!Number.isInteger(index) || index < 0 || index >= 1 << DATA_BITS) {
    throw new RangeError(`frame index ${index} out of range`)
  }
  const bits = []
  for (let b = 0; b < DATA_BITS; b++) bits.push((index >> b) & 1)
  const c = checksum(index)
  for (let b = 0; b < CHECK_BITS; b++) bits.push((c >> b) & 1)
  return bits
}

/** Returns the frame index, or null when the checksum does not match. */
export function decodeBits(bits) {
  if (bits.length !== CELLS) return null
  let index = 0
  for (let b = 0; b < DATA_BITS; b++) index |= bits[b] << b
  let c = 0
  for (let b = 0; b < CHECK_BITS; b++) c |= bits[DATA_BITS + b] << b
  return checksum(index) === c ? index : null
}

/** A frame flashes on every whole second of the timeline and on the final frame. */
export function isFlashFrame(index, totalFrames = TOTAL_FRAMES) {
  return index % FPS === 0 || index === totalFrames - 1
}
