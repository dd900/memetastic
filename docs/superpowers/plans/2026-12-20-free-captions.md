# Free captions implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add, position, style and reuse any number of text boxes without losing classic top/bottom editing.

**Architecture:** Use the existing caption list and custom fractional coordinates. Share the same text layout geometry between hit testing, editor display and export; keep editor-only affordances separate. Store lightweight caption snapshots, not bitmap copies.

**Tech Stack:** Java 8, Android API 14+, support libraries, Robolectric API 29.

**Spec:** ../specs/2026-12-20-free-captions-design.md

## Global Constraints
Start from tested e8351e4. Keep the same app ID, signing key and import features. No new runtime dependencies. Paths below are relative to app/src/main/java/net/gsantner/memetastic unless specified.

## Review Focus
1. Letterboxing or keyboard resizing must not shift the box relative to the image.
2. One pinch or drag must not consume dozens of undo steps.
3. Rotation must not reset box-specific fonts or selection.
4. Export must omit blank fields, prompts and outlines without changing the live document.
5. Rename and delete must not transfer layouts to unrelated templates.

### 1. Caption state and history
- [ ] Create extras/template-tests/CaptionEditorTest.java. Check blank start, third box, independent duplicate, delete/undo/redo, redo cleared by a new action and non-destructive Classic Layout. Run the test command below and confirm baseline failures.
- [ ] Update data/MemeEditorElements.java to replace top/bottom lookups with selection, normalized positions and independent caption copies. Group typing, style and gesture changes into undoable operations. Restore fonts by file path. Test undo after deleting the last box and state restoration.

### 2. Touch and rendering
- [ ] Add tests for a drag in a letterboxed preview, tap selection, pinch scaling, per-box styling, rotation, clean export and back/autosave with text only in the third box. Verify failures first.
- [ ] Update activity/MemeCreateActivity.java, app/src/main/res/layout/memecreate__content.xml, res/layout/memecreate__moar_controls.xml, res/menu/creatememe__menu.xml and res/values/strings.xml. Map touches through the inverse image matrix, use measured text bounds, distinguish taps from drag and pinch, and preserve the live document through save/share. Expose labeled Add Text, Undo, Redo, Classic Layout, Duplicate and Delete controls. Retest.

### 3. Template layouts and release
- [ ] Test explicit save, reopening with formatting and no words, renaming, deleting and reusing a filename. Verify failures before implementing.
- [ ] Store layout data using util/AppSettings.java and its changeTemplatePath hook. Wire the save action and restoration in activity/MemeCreateActivity.java. Prefer active editor state over saved templates. Verify existing imports and storage checks.
- [ ] Run `gradle -Pandroid.useAndroidX=true -I extras/template-tests.gradle :app:testFlavorDefaultDebugUnitTest`, `gradle test :app:assembleFlavorDefaultDebug` and `git diff --check`. Require green results, compare signing certificates with the tested APK, and request independent review before delivery. Report physical-device checks separately.
