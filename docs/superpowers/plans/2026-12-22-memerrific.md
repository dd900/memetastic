# Memerrific Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver Memerrific 2.0.0, a local transfer update for the tested Android app, and the complete fork source for review on GitHub.

**Architecture:** Build the exporter first against the tested identity. Reuse its archive format in the new app, separating font storage from templates and reusing existing import and directory controls. One branch preserves history; the exporter is a pinned intermediate commit, not a public release variant.

**Tech Stack:** Java 8 source, Android support library, API 17 minimum, SDK 29, JDK 11, Gradle 5.6.4, Robolectric native graphics. No new runtime dependencies.

**Spec:** `docs/superpowers/specs/2026-12-22-memerrific-design.md` — transfer and GitHub Issues approved. Issues enabled and verified.

## Global Constraints

- Work on `feature/memerrific`, preserving ed85078 behavior. Keep original Java packages where feasible, notices, GPLv3 source, CC0 localization and third-party terms.
- No automatic networking, uploading, deleting originals, copying live caption words, or importing absolute paths. Keep blocking work off the UI thread.
- Keep both debug APKs local. No signing keys, debug binaries, personal archives or local configuration in Git. No merge, force push, app store submission or GitHub release.
- Paths below: J = `app/src/main/java/net/gsantner/memetastic`, R = `app/src/main/res`, E = `extras/template-tests`.
- For every task use `gradle -Pandroid.useAndroidX=true -I extras/template-tests.gradle --max-workers 3 :app:testFlavorDefaultDebugUnitTest` (suite). Build with `gradle --max-workers 3 test :app:assembleFlavorDefaultDebug`. Record baseline and any failures before changes.

## Review Focus

- A failed export must never strand the old library or present a partial archive as successful.
- A second install must not collide with an upstream provider or start a destructive legacy migration.
- Invalid font bytes and mixed batches must not crash startup or hide working bundled fonts.
- Reimporting an archive must not overwrite edits, misassign a layout or escape a selected directory.
- Offline use must not initiate network traffic, including first launch and clipboard access.

---

### Task 1: Local exporter update

**Files:** J/service/LibraryArchive.java, J/activity/MoreInfoFragment.java, R/xml/prefactions__more_information.xml, R/values/strings.xml, app/build.gradle, E/LibraryTransferTest.java.

**Interfaces:** `LibraryArchive.write(AppSettings settings, OutputStream out) throws IOException`; version 1 ZIP with `manifest.json` and generated `images/<id>` and `fonts/<id>` entries. SHA-256 IDs for custom bytes, bundled basenames for bundled references. Manifest stores display filenames, asset kinds, layout geometry/styles and logical font IDs, favorites, hidden flags. No original filesystem paths, rendered memes or bundled payloads.

- [ ] Test `exportLibrary`: `assertFalse(manifest.contains("private caption")); assertFalse(manifest.contains(oldRoot.getPath())); assertArrayEquals(original, exported);` Include a legacy template-folder font, bundled favorite and rotated layout. `failedExportKeepsOriginals` forces an output error and checks source bytes and settings unchanged.
- [ ] Run suite; verify missing export workflow fails.
- [ ] Implement explicit More → Export library using Android document creation on API 19+ and a non-overwriting local file fallback on 17–18. Show completion only after closing successfully. Include inactive hidden library entries; report unavailable assets. Do not run old cleanup as part of export. Keep `io.github.gsantner.memetastic`, increment code 73 to 74 and mark this private update as transfer-only in UI.
- [ ] Run suite and build. Verify package and signer against `MemeTastic-ed85078-rotation-storage.apk` with aapt/apksigner. Preserve APK outside checkout before switching identity.
- [ ] Commit `Add explicit private library export for the tested installation` and record the revision.

### Task 2: Independent identity and offline startup

**Files:** app/build.gradle, app/src/main/AndroidManifest.xml, J/util/AppSettings.java, J/util/AppCast.java, J/service/AssetUpdater.java, J/util/ContextUtils.java, R/values/strings-not_translatable.xml, R/values/strings.xml, affected R/BuildConfig imports and localized labels, E/IdentityTest.java.

**Interfaces:** `BuildConfig.APPLICATION_ID` = `io.github.dd900.memerrific`, name Memerrific, version 2.0.0 code 75. Provider `${applicationId}.fileprovider`; unique test flavor ID. Existing activity classes remain addressable.

- [ ] `freshStartOffline`: `assertEquals("io.github.dd900.memerrific", app.getPackageName()); assertTrue(MemeData.isReady()); assertTrue(oldTemplate.exists());` Exercise a launch and local edit offline; assert no download jobs. Check distinct share provider and launcher resolution.
- [ ] Run suite and confirm old identity fails.
- [ ] Update package resources, generated imports, build flavors, identifiers and guard; remove automatic update scheduling. Keep old-ID filesystem cleanup out of new installs. Keep exported files accessible via explicitly selected folders. Verify intent filters and FileProvider sharing.
- [ ] Run suite, build and compare both packaged manifests. Commit `Give Memerrific an independent offline-first Android identity`.

### Task 3: Font library and editor

**Files:** J/activity/{FontsActivity,TemplateActions,SettingsActivity,MoreInfoFragment,MemeCreateActivity}.java, J/service/{TemplateFiles,AssetUpdater}.java, J/util/AppSettings.java, J/data/{MemeData,CaptionDocument}.java, J/ui/FontItemAdapter.java, app/src/main/AndroidManifest.xml, R/xml/{preferences_master,prefactions__more_information}.xml, R/values/strings*.xml, E/{FontLibraryTest,StorageSettingsTest}.java, extras/TemplateFilesTest.java.

**Interfaces:** `File AppSettings.getFontDirectory()`, key `pref_key__font_directory`, default files/fonts. `File getDefaultFont()` nullable and `void setDefaultFont(File font)` nullable on AppSettings. `String FontFiles.extension(File file) throws IOException` returns `.ttf` or `.otf` after validation. Reuse staged file publication and HTTPS handling, keeping image-only checks scoped to templates.

- [ ] `mixedFontBatch`: import bundled fixture copies `OpenSans.ttf` and `00_Pressuru.otf` into an empty custom directory plus duplicate and corrupt inputs. `assertEquals(2, added); assertEquals(1, duplicates); assertEquals(1, failed);` Test invalid signature/table offsets, unusable typefaces, oversized files, malformed shares and startup rescan. Test previews, pinned default/clear, layout rename, confirmed custom delete, fallback and clean export. `independentFontFolder` rejects both other paths and resets to private storage without moving files.
- [ ] Run suite; verify missing controls/behavior fail.
- [ ] Wire storage and scanner, always retain bundled fonts. Add More → Fonts with previews, default marker, custom-only management and Add Fonts file/multi-file, URL, explicit clipboard and confirmed Android font shares. Validate 20 MiB maximum, four HTTPS redirects, cancellation and partial counts. Preserve local image imports. Respect private storage without shared permission. Remap saved font paths and default on rename; prefer pinned then last-used then bundled for new text. Never silently move old fonts.
- [ ] Run suite plus `javac --release 8 -d "$T" "$J/service/TemplateFiles.java" extras/TemplateFilesTest.java && java -ea -Djava.io.tmpdir="$T" -cp "$T" TemplateFilesTest` with scratch T and J as above. Commit `Manage custom fonts independently from templates`.

### Task 4: Restore and verify the handoff

**Files:** J/service/LibraryArchive.java, J/activity/MoreInfoFragment.java, R/xml/prefactions__more_information.xml, R/values/strings.xml, E/LibraryTransferTest.java.

**Interfaces:** `LibraryArchive.Result LibraryArchive.restore(AppSettings settings, InputStream in) throws IOException` returns a summary of added, skipped, conflicting and failed records. Consume Task 1 schema and Task 3 validators.

- [ ] `roundTripAcrossRoots` checks template bytes, font mapping, rotation, favorites, hidden entries, old app unchanged and `assertEquals(0, secondImport.added);`. Test same-name/different-content, same-content/different-layout, unknown versions, duplicate entries, traversal, corrupt/truncated archives and decompression limits. Preserve existing layouts on conflicts.
- [ ] Run suite; expect missing restore failure.
- [ ] Add More → Import library with local file picker and confirmation. Validate manifest and bounded streamed entries before publishing. Cap payloads at 20 MiB each, 512 MiB total, 4096 entries and 4 MiB manifest, applying the same limits to export. Never extract arbitrary paths or links. Validate hashes and asset formats; restore fonts before image layouts. Keep existing files intact, report conflicts, refresh and show counts. Use a real archive produced by the pinned exporter tests against a fresh Memerrific data root.
- [ ] Run suite and both-build transfer check. Commit `Restore verified libraries without overwriting existing data`.

### Task 5: Attribution, documentation and publication

**Files:** J/activity/MoreInfoFragment.java, R/xml/prefactions__more_information.xml, R/raw/{project_team,maintainers}.md, R/values/strings*.xml, README.md, CHANGELOG.md, affected metadata and E/IdentityTest.java.

**Interfaces:** Public source `https://github.com/dd900/memetastic`, Issues, releases, help, What's New, privacy and credits. Upstream credit `https://github.com/gsantner/memetastic`.

- [ ] `morePageRoutes`: `assertEquals("https://github.com/dd900/memetastic/issues", issuesUrl);` Verify credits, readable offline privacy and licenses, no stale upstream support links. Run suite; confirm outdated links fail.
- [ ] Identify dd900 as maintainer; explicitly say based on MemeTastic by its developers and contributors, modified independently and not affiliated with or endorsed by them. Keep Gregor Santner's copyright, licensing and full source. Document feature changes since upstream, build/tests, folder defaults, offline editing, uninstall risks and transfer steps. Explain INTERNET is for user-requested HTTPS template/font downloads only, destination hosts receive requests, no analytics/uploads. Correct stale localized descriptions and obsolete distribution links.
- [ ] Run suite, standalone checks and APK build. Commit `Document Memerrific changes, credits and network use`.
- [ ] Independently review complete fork diff from 0c12a27 with focus on transfer, offline paths, publishing rules and signed APK identities. Reproduce and fix important issues, rerun checks. Verify APK signatures, package names and hashes. Keep binaries outside Git.
- [ ] Audit outgoing history, CI workflows and tracked files for secrets, personal details and build products. Verify dd900 remote, default branch, Issues, and duplicate PRs. Push only feature/memerrific, open PR against dd900/memetastic:master, verify URL, base and remote SHA. Report CI status separately from local tests. No merge or public APK upload.
