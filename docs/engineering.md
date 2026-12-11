# Rakho Android engineering guide

**Status — proposed implementation.** The screens illustrate product decisions. The Android editor, rendering engine and recovery guarantees still need implementation and device testing. Treat every limit and acceptance threshold below as a release proposal.

## Start with one repeatable export

Build the 40-second **Dhaka Diaries** project from screens 03–19 first. Use five locally available SDR clips lasting 7, 8, 9, 8 and 8 seconds, a music track and Bangla captions. The first deliverable is a playable vertical MP4 with accurate timing. Then interrupt the same project at 34 seconds and prove how much work can safely be reused.

| Capability | Initial supported scope | If unavailable |
| --- | --- | --- |
| Input | User-selected local files with readable tracks and working decoders | Request access, relink or let the creator replace a clip |
| Timeline | One video lane with hard cuts, static text, timed captions and a continuous audio mix | Disable unsupported effects before they enter the timeline |
| Export | 1080 × 1920 SDR, 30 fps, AVC video and AAC audio in MP4. Free and watermark-free | Offer 720p with explicit confirmation when supported. Preserve the draft if neither profile works |
| Export Rescue | Independently decodable video sections on validated configurations. Produce the final audio mix continuously | Offer a standard render and state that completed sections cannot be reused |
| Later scope | HDR, 4K output, speed changes, crossfades, overlapping video layers and automatic transcription | Gate each feature on its own capability checks and device evidence |

Output support depends on the device encoder. Match decoder, encoder, profile, resolution, frame rate and color requirements during preflight. Treat a change from HDR to SDR as a visible creative choice. [Media3 format and HDR support](https://developer.android.com/media/media3/transformer/supported-formats)

## Boundaries and ownership

Use Kotlin, coroutines and Jetpack Compose. Start with packages that enforce these responsibilities. Split into Gradle modules when independent builds or tests justify it.

| Boundary | Responsibility | Contract |
| --- | --- | --- |
| UI and navigation | Studio, picker handoff, timeline, export queue, recovery, history and settings | Compose reads immutable state from ViewModels and emits actions. Route by stable ID. Reopen a job after rotation or process death |
| Editing domain | Pure operations on a versioned timeline | Reject negative ranges and dangling references. Use half-open intervals and integer microseconds. Convert frame and sample indices with rational arithmetic |
| Persistence | Room transactions, source references, history, job state and files | Commit an edit and the new revision together. Show *Saved locally* only after commit. Preserve prior versions on failed migration |
| Playback and rendering | Translate the same edit model into preview and export plans | Hide Media3 behind adapters. Use a consistent crop matrix, rotation, text layout, clip boundaries, volume envelope and color policy |
| Export coordinator | Capability checks, exclusive job ownership, section reuse, recovery and publishing | One active encoder job per device initially. Persist a lease and attempt ID. Ignore callbacks from superseded attempts |

Keep decoder work, file hashing and database access off the main thread. Respect the thread confinement of the chosen media API. Release decoders and surfaces on lifecycle changes. Use bounded thumbnail caches and cancel obsolete seeks. The [Compose state model](https://developer.android.com/develop/ui/compose/architecture) and [Media3 composition APIs](https://developer.android.com/media/media3/transformer/multi-asset) provide the reference patterns. Pin all Media3 artifacts to one tested version and isolate unstable APIs inside the adapters.

### Persist the minimum needed to recover

| Record | Store |
| --- | --- |
| Project and revision | Stable ID, current revision, parent, schema version, canvas, ordered tracks, immutable edits, timestamps and the font and effect versions used |
| Source | App-local ID, content URI, grant status, optional private copy, size, duration, orientation, track details and verified content digest |
| Export attempt | Job and attempt IDs, pinned revision, output profile, renderer version, destination, state, last confirmed time, error class and sanitized diagnostic code |
| Section | Job, start and end frame, dependency digest, encoder settings, codec configuration, length, file checksum, verification state and private relative file name |

Autosave each committed edit. Coalesce gestures while dragging and commit on release. A restore creates a separate draft. An active export retains its pinned revision even if the user edits another copy. Reference-count retained source copies across revisions and jobs before cleanup. Export Room schemas to version control and test every supported upgrade with fixture data using [Room migration testing](https://developer.android.com/training/data-storage/room/migrating-db-versions).

## Export Rescue implementation

**Do not assume that Media3 can resume arbitrary failed edits.** [Transformer.resume](https://developer.android.com/reference/androidx/media3/transformer/Transformer#resume(androidx.media3.transformer.Composition,java.lang.String,java.lang.String)) covers previously cancelled MP4 exports with one sequence of continuous audio and video and no speed changes. It requires a different output path. The interrupted multi-track example needs an independently tested recovery path.

### State changes

| Current state | Allowed next states | Durable evidence |
| --- | --- | --- |
| Queued | Checking, cancelled | Pinned project and profile |
| Checking | Rendering, needs input, failed, cancelled | Source access, space estimate, capability report and sample results |
| Rendering | Paused, needs input, assembling, failed, cancelled | Last verified sections and affected time range |
| Paused or needs input | Checking, cancelled | Reason, retained work and any approved substitution |
| Assembling | Publishing, paused, failed, cancelled | Final track validation and private file checksum |
| Publishing | Completed, failed | Output URI and publish intent recorded before making the file visible |
| Failed | Checking on explicit retry, cancelled | Actionable cause or a clear unknown-error message |

Completed and cancelled jobs are terminal. A retry gets a new attempt ID. If an interrupted job has a stale lease, reconcile its files and destination before offering resume. Serialize cancel and publish so the UI cannot promise cancellation after a file is visible.

### Render and verify

1. **Freeze inputs.** Pin the revision and profile. Reopen every source and check the selected tracks. Estimate peak disk use across protected copies, temporary video sections, audio, the assembled file, the pending gallery copy and a safety margin. Check again before each large write.
2. **Probe costly ranges.** Sample a few seconds where formats change or overlays peak. Include the failing range on retry. Present a passed sample as a partial test. If the failing clip is ambiguous, highlight the interval and offer inspection.
3. **Plan video sections.** Try 120-frame sections at 30 fps. Use the same output profile throughout, force an independently decodable start and decode any required input pre-roll. Discard pre-roll frames outside the requested interval. Carry absolute project time through text and effects.
4. **Commit verified work.** Write a temporary section, close and sync it, validate sample count, first sync frame, timestamps, track configuration and decode at both edges. Hash the bytes, rename within the same filesystem, then commit its manifest entry in Room. Only count verified sections as saved. After a crash, discard partial writes and recheck manifest entries against files.
5. **Recover selectively.** Compare each section's dependency digest against the current render plan. Include the contributing source byte digests, trims, speed, captions, effect parameters, transition handles, output profile and renderer version. Invalidate all affected ranges, including neighboring frames influenced by edits. If the input identity is uncertain, render again. Seek explicit approval for a compatibility copy. Keep the original unchanged.
6. **Assemble the MP4.** Remux compatible video samples with normalized presentation times. Check codec initialization data and timing continuity across every join. Render the complete audio mix once against the same clock to avoid cumulative AAC padding. If tracks cannot be safely joined, explain the fallback and offer a full render. Never join MP4 files by appending their bytes.
7. **Publish exactly once.** Check duration, track presence, frame order and playable boundaries. On Android 10 and later use [MediaStore pending items](https://developer.android.com/training/data-storage/shared/media) while copying. Persist the URI before clearing the pending flag. On restart reconcile an existing published URI before creating another. For earlier systems use a user-selected document destination if supported. Share only after success, using a [temporary read grant](https://developer.android.com/training/secure-file-sharing/share-file).

In the example, the first eight sections cover 32 seconds or 960 frames. A fault at 34 seconds leaves 240 video frames to render when the last clip alone changes. Audio mixing, verification and publishing still take time. The saved video duration is not a prediction of wall-clock time saved.

## Permissions, privacy and background processing

- Request selected media through the [Android Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker). Persist URI grants when available. Handle revoked access, unavailable cloud files and deleted originals separately. Offer an opt-in private copy with an up-front storage estimate. A saved edit alone cannot restore deleted footage.
- Keep source copies and recoverable sections in durable app-private storage. Keep disposable thumbnails and proxies in cache. Explicitly exclude sensitive databases and media from applicable cloud backup and device transfer rules and verify both paths against [Android backup behavior](https://developer.android.com/identity/data/autobackup). Explain what uninstalling or clearing app data removes.
- Start an export from a visible user action. On Android 15 and later use the [media processing foreground service type](https://developer.android.com/develop/background-work/services/fgs/service-types) with the required foreground-service permissions and a progress notification. Keep the cancellation action available in the app. On older releases offer foreground-only export until a compatible background path has passed review.
- For apps targeting Android 15 or higher, account for the shared six-hour background budget per 24-hour window for this service type. Commit progress continuously. On timeout stop work and call `stopSelf()` promptly. Preserve the last committed section and offer user-initiated continuation. Test timeout and launch denial using [Android service timeout guidance](https://developer.android.com/develop/background-work/services/fgs/timeout).
- No account or network dependency for editing local files. Request microphone access only when recording starts. Keep media, file names, URIs, captions and content digests out of telemetry. If diagnostics are added, show the exact report before sharing. Use synthetic test assets in CI.

## Acceptance gates

Apply the [device test protocol](quality-and-release.md) before enabling recovery for a device and output combination. Use the [screen guide](screen-spec.md) for each visible action and error. Record the build, Android version, device model, codec names, fixture revision and measured results with the release candidate.

| Test | Pass condition |
| --- | --- |
| Baseline and recovery | Both exports decode all 1,200 frames in order. A burned-in counter has no gaps or duplicates. Duration is within one frame of 40 seconds. The flash and 48 kHz audio click differ by at most one frame (33⅓ ms at 30 fps) at each join and the last frame after accounting for audio priming |
| Interrupted writes | Terminate the process during section write, after rename, after database commit and during publishing. No partial gallery item, duplicate output, corrupt draft or false success remains after reconciliation |
| Reuse correctness | Failure at 34 seconds reuses eight verified video sections when eligible. Changing the first caption invalidates the overlapping sections. Changing resolution invalidates all video sections |
| Repair safety | Declining a fix preserves the draft. Accepting it affects the current job only. Source digests remain unchanged. Corrupt cache entries are regenerated |
| Device pressure | Deny access, run out of space during writing, revoke a grant, exhaust the foreground budget and remove the encoder. Each case returns an actionable state and keeps existing edits |
| Editing fidelity | Compare preview and decoded frames at cuts, text changes and end frames. Confirm Bangla conjuncts, mixed scripts, orientation, safe-area guides and audio levels on physical devices |

Keep Export Rescue behind a capability flag. Disable it on any configuration with repeatable corruption, timing drift or duplicate publication. Preserve the normal export path and users’ existing drafts during rollback.
