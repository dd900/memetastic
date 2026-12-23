# Memerrific

An Android meme editor maintained by [dd900](https://github.com/dd900). No ads or watermarks. Create a meme from a template, your gallery, the camera or an image shared from another app.

**Memerrific is based on [MemeTastic](https://github.com/gsantner/memetastic) by the MemeTastic developers and contributors.** This is an independently modified fork, not the original app. The original developers are not affiliated with this fork, do not endorse it and are not responsible for it.

[Source](https://github.com/dd900/memetastic) · [Report an issue](https://github.com/dd900/memetastic/issues) · [Changes](CHANGELOG.md) · [Releases](https://github.com/dd900/memetastic/releases)

## Install

Download [Memerrific-2.0.0.apk](https://github.com/dd900/memetastic/releases/download/v2.0.0/Memerrific-2.0.0.apk) from [GitHub Releases](https://github.com/dd900/memetastic/releases/latest) and open it on Android. The app uses an orange grin on black.

**Switching from a Memerrific debug build?** Android cannot install the release over a debug build signed with a different key. Keep copies of your original templates and fonts outside the app before uninstalling. Uninstalling removes private files, saved layouts, favorites and settings. Changing the storage folder does not move files. The original MemeTastic app can stay installed.

## What’s new in 2.0.0

- **Create → ⋮ → Add template** accepts one or more JPEG, PNG or WebP images. Use files, a direct HTTPS URL, the clipboard or Android Share. A single shared image can also open directly in the editor. Long-press a custom template to rename or delete it.
- **Hide a template:** Long-press it and tap **Hide**. To restore it, open **More → Hidden Templates**, long-press it and tap **Unhide**.
- **Fonts → Add fonts** is in the bottom navigation. Import TTF and OTF from the same sources. Preview each typeface and tap it to set or clear the default. New captions prefer the pinned font, then the last used font, then a bundled font. Rename or delete custom fonts only. Renaming updates saved layouts.
- **Add text** for each caption. Tap to edit, drag to move, pinch to resize and twist to rotate. Text settings include color, outline, capitalization, a rotation slider and a 0° reset. Use **Select text box** for overlapping captions. Duplicate, delete, undo or redo. **Classic Layout** adds top and bottom captions.
- **Save Template Layout** remembers positions and styles for a template, not the words. Save with no boxes to clear it.

Imports copy files, skip byte duplicates in the custom folder and preserve different files with the same name. Limit: 20 MiB per file; images up to 32 megapixels and 16,384 pixels per side. Use only assets you have permission to use.

## Storage

**More → Settings → Storage** selects three independent folders. Memes go directly in the selected save folder (default `Pictures/memetastic`), without an extra `/memes`. Custom templates and fonts default to private app storage. Indexes stay internal. Shared folders require storage access and must be writable. Switching folders never moves files. Deleting a custom asset removes the actual file in the selected folder, even if you put it there manually.

`io.github.dd900.memerrific` installs beside the old app. Android does not let it read another app’s private storage. **Keep the old app installed until you verify your library.** Uninstalling deletes that app’s private data.

Use **Create → ⋮ → Add template** for the original images and **Fonts → Add fonts** for font files. These imports do not restore layouts, favorites or hidden status.

## Privacy and network permission

**Editing, saving and local imports work offline.** Android grants `INTERNET` at install time. Memerrific uses it only to fetch a template or font when you confirm a direct HTTPS URL, including a pasted link. The host and any HTTPS redirect hosts (up to four) receive the request, including your IP address and requested path. Blocking network access only prevents URL imports in the app. No automatic downloads, telemetry or uploads. The clipboard is read only when you choose it. External links open in your browser; sharing and cloud file providers are handled by the apps you select.

## Build and test

Use JDK 11, Android SDK platform 29, build tools 29.0.3 and `ANDROID_HOME`. The wrapper uses Gradle 5.6.4. The optional Robolectric suite runs on API 29 with AndroidX enabled only for tests.

```sh
./gradlew -Pandroid.useAndroidX=true -I extras/template-tests.gradle :app:testFlavorDefaultDebugUnitTest
./gradlew :app:assembleFlavorDefaultDebug
./gradlew :app:assembleFlavorDefaultRelease
```

Debug and unsigned release APKs are under `app/build/outputs/apk/flavorDefault/` in `debug/` and `release/`. Sign your own release with `apksigner`. No signing key is distributed. The full corresponding source is available in this repository. Retain the source for the exact build you distribute.

## Licensing

Copyright (C) 2016-2023 Gregor Santner \<gsantner AT mailbox DOT org \>
The app is licensed GPL v3. Localization files (strings\*.xml) are licensed CC0 1.0.
See the [third-party licenses](app/src/main/res/raw/licenses_3rd_party.md).

If you publish an app based on MemeTastic you MUST
* Comply with the terms of [GNU General Public License Version 3](https://www.gnu.org/licenses/gpl-3.0.html)
* Keep existing copyright notices in the app and hand out full source code on anybody's request
* Show that the app is `based on MemeTastic`. Include a link to https://github.com/gsantner/memetastic
* Show that the app is not MemeTastic but a modified/custom version, MemeTastic developers are not related to modified versions and do not endorse your product
