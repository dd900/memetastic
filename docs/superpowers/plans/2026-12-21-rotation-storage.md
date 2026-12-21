# Rotation and storage implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans for native execution.

**Goal:** Rotate individual captions and separate exported images, custom templates and private indexes.

**Architecture:** Extend the shared caption renderer. Resolve File paths through AppSettings and AssetUpdater; run upgrade work on the serialized asset loader before indexing.

**Tech Stack:** Android Java, existing support library, Gradle, API 29 Robolectric native graphics.

**Spec:** docs/superpowers/specs/2026-12-21-rotation-storage-design.md

## Global Constraints
No new runtime dependencies. Never remove unverified originals, directories, exported memes or unrelated files. No change to package or signing key.

## Review Focus
- Twist plus pinch is a single undo; rotated corners remain selectable.
- Missing angles in old layouts mean zero.
- A folder change cannot redirect a pending migration or mix indexes.
- Failed or conflicting copies preserve originals and unrelated destination data.
- No external permission is needed to use internal templates.

## 1. Rotate captions
- [ ] Add CaptionViewTest.twistAndPinch and CaptionActivityTest layout round-trip assertions: rotate 90°, check inverse hit test, export, undo to 0°, reset, duplicate and missing-angle fallback.
- [ ] Run the suite below; expect missing rotation support.
- [ ] Add int rotation to CaptionDocument.Box, copy and persist it. Rotate Canvas and inverse-map taps in CaptionView. Share one checkpoint with pinch. Add degree slider/reset in ui__memecreate__text_settings.xml and MemeCreateActivity.
- [ ] Run suite; commit green rotation changes.

## 2. Storage and upgrade
- [ ] Add TemplateRegressionTest checks for exact getMemesDir, private getCustomAssetsDir, isolated indexes, byte equality, retained exports, path links, no-permission retry, conflicting names and second launch. Update old external index assertion.
- [ ] Run suite; expect old /memes and /templates paths.
- [ ] Implement AppSettings.getTemplateDirectory(), AssetUpdater directory/index resolution, and serialized migration before scanning. Pin old root, reject links, stage copies, verify bytes and persist remapped preferences before source removal. Keep pending work on failure. Avoid legacy recursive cleanup. Refresh created memes on reload; gate only external accesses in MainActivity and TemplateActions.
- [ ] Run suite; commit green storage changes.

## 3. Settings and delivery
- [ ] Add SettingsActivity tests for selecting and resetting each folder independently and rejecting unwritable or identical folders. Run red.
- [ ] Wire preferences_master.xml, preference keys, labels and SettingsActivity folder dialogs. Validate writable local directories and refresh the library on return. Document uninstall and upgrade behavior in README.md.
- [ ] Run `gradle -Pandroid.useAndroidX=true -I extras/template-tests.gradle --max-workers 3 :app:testFlavorDefaultDebugUnitTest` (all pass), standalone TemplateFilesTest and `gradle --max-workers 3 test :app:assembleFlavorDefaultDebug`. Commit. Independently review against 815a55f, test fixes and verify APK signature against the tested build.
