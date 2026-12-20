# Template management implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Import, reuse and manage custom templates from the gallery and Android Share.

**Architecture:** Route every source through one serialized background importer. Reuse AssetUpdater's custom directory, scanner and gallery refresh.

**Tech Stack:** Java 8, Android SDK 29, Gradle 5.6.4, build tools 29.0.3.

**Spec:** ../specs/2026-12-20-templates-design.md

## Global Constraints
Min SDK 14. No new runtime dependencies. No automatic downloads or modification of originals.

## Review Focus
1. Identical bytes under different names: skip.
2. Different bytes under the same name: keep both.
3. Bad or interrupted input: no partial template; continue the batch.
4. Untrusted shares and clipboard URLs: require confirmation before import.
5. Invalid rename or deletion outside custom folder: refuse without changing files.

Paths below are relative to app/src/main; Java paths relative to java/net/gsantner/memetastic.

### 1. File operations
- [ ] Add `extras/TemplateFilesTest.java` at repo root. Assert duplicate import returns null, name collision preserves both contents, interrupted streams leave no file, and traversal, occupied rename and outside deletion fail. Run with javac/java -ea; first expect missing TemplateFiles.
- [ ] Create `service/TemplateFiles.java`: `File add(InputStream source, String name)`, `File rename(File file, String name)`, `boolean delete(File file)` scoped to the custom directory. Bound staged copies, validate before publishing, compare equal-sized files and clean up on failure. Retest with assertions enabled.

### 2. Import sources and gallery
- [ ] Reproduce missing Add template and multiple-share handling on baseline. Test mixed valid and invalid selections and cancelled share/clipboard confirmation.
- [ ] Update `activity/MainActivity.java`, `res/menu/main__menu.xml`, `res/values/strings.xml`, `AndroidManifest.xml` and `activity/MemeCreateActivity.java`. Route picker, clipboard, confirmed SEND/SEND_MULTIPLE and explicit HTTPS through `importTemplates(List<Uri> sources)`; keep editor choice and EDIT. Use timeouts, size and decode checks, cancellation, per-item errors and one refresh via `service/AssetUpdater.java`. Update repository README.md network and import instructions.
- [ ] Run `bash gradlew :app:assembleFlavorDefaultDebug`. Verify each source, permission denial, bad URL, partial batch, counts and persistence after restart on Android.

### 3. Manage templates
- [ ] Verify baseline long-press lacks rename/delete. Check rename of hidden and favorite templates, delete cancellation and protection of bundled images.
- [ ] Extend `ui/MemeItemAdapter.java` and `res/menu/memeitemadapter__popup_menu.xml` for custom items only. Use task 1 operations, update path references in `util/AppSettings.java` after success and refresh the gallery. Check index metadata in `service/AssetUpdater.java` on reload.
- [ ] Rerun storage assertions, debug build, Android checks and `git diff --check`. Report unverified device behavior separately.
