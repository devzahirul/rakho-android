# Rakho screen guide

Use these screen numbers in implementation tasks, screenshot tests and bug reports. Each group links to four design frames. The frames describe an Android product concept. The clickable demo uses still images and timed transitions. It cannot validate a codec, recover a damaged file or save a video.

## How the screens fit together

- **Create** from Studio (02) through selection and arrangement (03–04) into the timeline (05). A returning user can open an existing draft directly.
- **Edit** on the timeline. Tools (06–12) return to the same project, playhead and selection. Committing an adjustment creates one undoable change. Cancelling discards the pending adjustment.
- **Export** through settings, checks and progress (13–15). Successful jobs go straight to the saved result (19). Show recovery (16–18) only for an eligible failure.
- **Return** through the four top-level destinations Studio (02), Projects (21), Exports (20) and Settings (24). Preserve each tab's scroll position. Opening a job or draft from a notification must resolve its actual current state.

### Shared design and accessibility

The reference canvas is 412 × 892 with 1236 × 2676 PNGs. Use adaptive layouts, system insets and scalable text. Let tool rows scroll on narrower devices. Keep the active field and confirm action reachable above the keyboard. The system draws the status and gesture bars.

| Role | Reference | Usage |
| --- | --- | --- |
| Canvas and surfaces | `#101113`, `#1C1D21`, `#292B30` | Separate the preview, control sheets and raised buttons. |
| Text | `#F7F8F9`, `#AAACB6` | Use a scrim under labels on bright footage. |
| Action and progress | `#D2FC57` | Pair with dark labels and a selected state or completion message. |
| Captions and warnings | `#C4AFFF`, `#FFB478` | Identify caption tracks and problems with text or icons as well as color. |
| Type | Manrope and Noto Sans Bengali | Preserve Bengali shaping in both preview and the encoded output. |

Target 48 dp touch areas even where visible icons are smaller. Give every control an accessible name, value and selected state. Offer step buttons or editable values for drag gestures. Announce errors and completed steps without reading every progress update. Test with TalkBack, enlarged fonts and both language choices. Avoid including filenames or personal media in diagnostics.

## 01–04 · Start a project

[Open the project creation board](../design/Boards/01-start-a-project.png)

| Screen | Main interaction | Edge cases to implement |
| --- | --- | --- |
| 01 Welcome | Choose the app language and start locally without signing in. | Skip on later launches. Explain that recovery depends on the project and device. Defer media access until selection. |
| 02 Studio | Resume the last draft, browse recent work or start a project. | With no drafts, lead with **New project**. Display the actual export terms. Route missing media to 23. |
| 03 Select media | Use the system picker, then show an ordered selection tray with clip count and duration. Remove an item to renumber the tray. | Preserve the prior selection on picker cancellation. Identify unreadable items individually. Disable **Arrange clips** when empty. The gallery grid is illustrative. |
| 04 Arrange clips | Edit the project name, choose the aspect ratio and reorder clips. **Start editing** creates a draft once. | Support **Move earlier** and **Move later**. Keep the order when returning from the picker. On save failure retain the list and offer retry. |

## 05–08 · Edit the timeline

[Open the timeline board](../design/Boards/02-edit-the-timeline.png)

| Screen | Main interaction | Edge cases to implement |
| --- | --- | --- |
| 05 Timeline | Scrub synchronized video, caption and audio tracks. Select a clip to trim, or enter a tool from the bottom row. | Show **Saved locally** only after a successful write. On failure keep edits visible, offer retry and warn before exit. Preserve playhead and zoom during rotation. |
| 06 Trim and split | Adjust endpoints or split at the playhead. Show the selected clip, resulting duration and linked edits before applying. | Disable zero-length cuts. Keep source files intact. Provide frame steps. Recalculate affected caption and audio ranges and support undo. |
| 07 Audio mixer | Choose local music, extract audio or record a voiceover. Preview volume and speech ducking before confirming. | Ask for microphone access only when recording. If denied, leave music import available. Explain when a selected clip has no audio. |
| 08 Color and looks | Preview a look, set intensity and explicitly opt into applying it to all clips. | Default to the selected clip. Preserve the previous look on cancel. Hide unsupported presets and flag effects that change export eligibility. |

## 09–12 · Style the story

[Open the captions and canvas board](../design/Boards/03-style-the-story.png)

| Screen | Main interaction | Edge cases to implement |
| --- | --- | --- |
| 09 Bangla captions | Tap a line to seek, edit text and adjust its range. Insert a manual line at the playhead. | Support mixed Bangla and English input, multiline text and composition with the keyboard. Explain invalid timing before saving. The demo lines are prewritten. |
| 10 Caption style | Preview font size, placement, preset and highlighted words. Show how many captions a bulk edit affects. | Keep marks and conjuncts together. Provide named swatches and positional adjustments. Check text against bright and dark frames. |
| 11 Canvas and safe area | Choose the crop, fit mode and optional overlay guides. Preview caption positions after changing the canvas. | Guides approximate social controls. Exclude guides from the output. Warn when the new crop hides text and let the user reposition it. |
| 12 Choose cover | Pick a frame or image and add a title. **Save** updates the project cover. **Save frame** creates a separate still. | Report a failed image write without losing the selected frame. The recipient app determines whether it displays a custom cover. |

## 13–16 · Export and identify a problem

[Open the export and recovery board](../design/Boards/04-export-recover.png)

| Screen | Main interaction | Edge cases to implement |
| --- | --- | --- |
| 13 Export settings | Select output size, frame rate, format and quality. Show estimated size, price, watermark status and whether Rescue is available. | Explain unavailable combinations. Recheck whenever the draft or settings change. Treat 4K and 60 fps as capability-dependent options. |
| 14 Export check | Report source access, available space including temporary files, sample renders and cost. Start one job against the checked revision. | Link each failed check to a remedy and retry. Distinguish an untested sample from a pass. A successful sample cannot guarantee the entire render. |
| 15 Export progress | Show verified duration, progress and an estimate when available. **Continue in background** opens 20. | Separate user pause, interruption and failure. Only show actions the worker can honor. Keep the job identifiable after the app restarts. |
| 16 Export Rescue | Show the affected clip and time when known. Display exactly how much work is reusable. Offer **Preview fix** or return to the affected timeline range. | For missing sources open 23. For low space state what must be freed. If diagnosis is uncertain, say so and offer retry or a compatible full export. |

## 17–20 · Recover, finish and share

[Open the completion board](../design/Boards/05-finish-share.png)

| Screen | Main interaction | Edge cases to implement |
| --- | --- | --- |
| 17 Preview fix | Compare matching timestamps in the original and temporary copy. Show the affected range and quality change. **Use copy & resume** applies to this job only. | Provide a toggle alongside the divider. Label an unavailable original preview. If conversion fails, keep the draft and offer replacement or a new render. **Keep original** returns to 16. |
| 18 Resume export | Verify saved sections and explain how much was reused. Separate rendering, assembly and final validation. | Explain any reduction in reusable work. Repeated taps must resume one job. Enable **View result** only after the output is published. |
| 19 Saved to gallery | Show the playable final file, actual duration, size and resolution. Open the Android share sheet only on **Share video**. | If publishing fails, keep recoverable work and offer retry. If sharing is cancelled, stay here. **Done** returns to Studio. |
| 20 Exports | Filter jobs by status. Reopen a running job, review an interrupted one or play a completed result. | This board shows the earlier paused state of the sample job. Replace that row once it succeeds. Handle an externally deleted output with a clear route back to the draft. |

## 21–24 · Manage projects

[Open the project management board](../design/Boards/06-manage-projects.png)

| Screen | Main interaction | Edge cases to implement |
| --- | --- | --- |
| 21 Projects | Search, sort, archive and reopen drafts. Show the missing clip count inline. | Preserve search and filters when returning. Distinguish an empty library from no matches. Explain what deleting a draft removes and protect active exports. |
| 22 Version history | Inspect saved revisions and **Restore a copy** with a new draft identifier. | Keep the current draft unchanged. Explain that a saved revision may still depend on source files. Route missing inputs to 23. |
| 23 Relink media | Show the last preview and known source details. Ask the user to select a replacement, validate its usable range and confirm the match. | Duration and resolution alone cannot prove identity. Reject an insufficient timeline range. Keep cuts intact on cancellation and invalidate stale renders after replacement. |
| 24 Settings | Choose interface and caption languages separately. Set preview quality, export defaults, history retention and temporary storage preferences. | Apply defaults to future work. Before cleanup, show space reclaimable and protect files serving active or resumable jobs. Explain any loss of recovery options. |

## Reference recovery walkthrough

Use **Dhaka Diaries**, a five-clip project lasting 40 seconds. The sample clip lengths are 7, 8, 9, 8 and 8 seconds. Clip 5 begins at second 32. Under the proposed four-second checkpoint policy, a failure at second 34 leaves eight complete sections if all eight pass validation.

1. Display **80% saved** on 16. Seek to the failure at second 34 and distinguish it from the safe restart at second 32.
2. On 17, disclose that the final eight seconds will use a 1080p H.264 copy for this export. Keep the 4K HEVC source unchanged.
3. After approval, reuse only verified, compatible sections. At second 36, screen 18 can show **90% saved**.
4. Join and validate the output, then publish it once. Confirm the file opens from 19 and the job appears once under **Completed** on 20.

The percentages, checkpoint spacing, price and estimated times in these frames illustrate one proposed flow. Derive production values from the actual job. If a transition or audio change reaches into an earlier section, recalculate the reusable range before offering resume.
