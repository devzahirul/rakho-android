# Contributing to Rakho

## Work on an issue

Use the [roadmap](docs/roadmap.md) to pick an unblocked issue. Name the branch after the change and reference the issue in the pull request. Keep the proposed behavior, implementation, tests and evidence together. Ask a second reviewer to check changes affecting saved drafts, publishing or recovery.

- Confirm the intended [screen behavior](docs/screen-spec.md) and describe cancellation, missing media and unsupported configurations.
- Prefer a focused change with executable tests. Record a failing regression case before fixing a media bug.
- Attach device, OS, codec, fixture revision and decoded timing evidence for an export change. Include before and after screenshots for visible changes, including mixed-script text.
- Use synthetic fixtures. Exclude personal videos, source URIs, raw logs, local machine paths, signing material, tokens and private device identifiers.
- Keep reversible fallback behavior. Document schema changes, migration tests, retention and the rollback plan.

Review [engineering boundaries](docs/engineering.md) and [release gates](docs/quality-and-release.md) before enabling a new export profile. The Android project setup belongs to [issue 1](https://github.com/devzahirul/rakho-android/issues/1).

## Check the design checkout

Run from the repository root in Node 24.

```sh
node tools/verify.cjs
```

The design checks require no package installation. To rebuild the reference PNGs on a Windows workstation with Microsoft Edge, install the pinned direct dependencies listed in [package.json](package.json). Use a clean checkout, since the renderer replaces generated output.

```sh
npm install
npm run design:render
npm run design:pack
node tools/verify.cjs
```

The renderer uses Playwright in a separate headless Edge session. The packer creates the complete ZIP and the smaller bundles under `release-assets/`. It reads every archive back, checks its CRCs and compares each member with the design tree. Font, image and browser changes can change output bytes. Review changed renders visually, especially Bangla shaping and the crop guides.

## Publish a design revision

1. Keep new media and its usage rights documented. Preserve the notices under [design/Source/art](design/Source/art).
2. Verify the 24 screenshots, all six boards and recovery steps. Check the phone layout and keyboard navigation in the offline demo.
3. Use a new design tag, update download links and copy the reviewed checksum manifest into `docs/SHA256SUMS.txt`. Review the archive membership before upload.
4. Attach the eight ZIPs and checksum file to a draft release. Verify each remote digest and byte count, then publish the tag and release together. Keep older release assets intact.

The Android Play release has a separate approval and testing process. A design tag certifies the handoff only.
