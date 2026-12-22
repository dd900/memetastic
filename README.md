# Memerrific

An Android meme editor maintained by [dd900](https://github.com/dd900). No ads or watermarks. Create a meme from a template, your gallery, the camera or an image shared from another app.

**Memerrific is based on [MemeTastic](https://github.com/gsantner/memetastic) by the MemeTastic developers and contributors.** This is an independently modified fork, not the original app. The original developers are not affiliated with this fork, do not endorse it and are not responsible for it.

[Source](https://github.com/dd900/memetastic) · [Report an issue](https://github.com/dd900/memetastic/issues) · [Changes](CHANGELOG.md) · [Releases](https://github.com/dd900/memetastic/releases)

## What’s new in 2.0.0

- **Create → ⋮ → Add template** accepts one or more JPEG, PNG or WebP images. Use files, a direct HTTPS URL, the clipboard or Android Share. A single shared image can also open directly in the editor. Long-press a custom template to rename or delete it.
- **More → Fonts → Add fonts** accepts TTF and OTF from the same sources. Preview each typeface and tap it to set or clear the default. New captions prefer the pinned font, then the last used font, then a bundled font. Rename or delete custom fonts only. Renaming updates saved layouts.
- **Add text** for each caption. Tap to edit, drag to move, pinch to resize and twist to rotate. Text settings include color, outline, capitalization, a rotation slider and a 0° reset. Use **Select text box** for overlapping captions. Duplicate, delete, undo or redo. **Classic Layout** adds top and bottom captions.
- **Save Template Layout** remembers positions and styles for a template, not the words. Save with no boxes to clear it.

Imports copy files, skip byte duplicates in the custom folder and preserve different files with the same name. Limit: 20 MiB per file; images up to 32 megapixels and 16,384 pixels per side. Use only assets you have permission to use.

## Storage and transfer

**More → Settings → Storage** selects three independent folders. Memes go directly in the selected save folder (default `Pictures/memetastic`), without an extra `/memes`. Custom templates and fonts default to private app storage. Indexes stay internal. Shared folders require storage access and must be writable. Switching folders never moves files. Deleting a custom asset removes the actual file in the selected folder, even if you put it there manually.

`io.github.dd900.memerrific` installs beside the old app. Android does not let it read another app’s private storage. **Keep the old app installed until you verify your library.** Uninstalling deletes that app’s private data.

1. If you used the earlier development build, install the matching, same-signed transfer update over it. Do not uninstall to work around a signature mismatch. This private update is not for official store builds.
2. In the old app choose **More → Export library to Memerrific**. Save the ZIP locally outside either app’s private folders. It includes the active custom templates folder, its TTF/OTF files, layouts, favorites and hidden entries. Repeat for other template folders. Treat the ZIP as private: it includes hidden images.
3. In Memerrific choose **More → Import library** and select that ZIP. Check counts, fonts and layouts before removing anything. Existing layouts win conflicts. Keep the backup if anything failed. Rendered memes and settings are not transferred; reselect shared folders yourself. For a clean start, skip transfer and import files directly.

## Privacy and network permission

**Editing, saving, local imports and library transfer work offline.** Android grants `INTERNET` at install time. Memerrific uses it only to fetch a template or font when you confirm a direct HTTPS URL, including a pasted link. The host and any HTTPS redirect hosts (up to four) receive the request, including your IP address and requested path. Blocking network access only prevents URL imports in the app. No automatic downloads, telemetry or uploads. The clipboard is read only when you choose it. External links open in your browser; sharing and cloud file providers are handled by the apps you select.

## Build and test

Use JDK 11, Android SDK platform 29, build tools 29.0.3 and `ANDROID_HOME`. The wrapper uses Gradle 5.6.4. The optional Robolectric suite runs on API 29 with AndroidX enabled only for tests.

```sh
./gradlew -Pandroid.useAndroidX=true -I extras/template-tests.gradle :app:testFlavorDefaultDebugUnitTest
./gradlew :app:assembleFlavorDefaultDebug
```

Debug APKs are under `app/build/outputs/apk/flavorDefault/debug/`. No signing key is distributed. The full corresponding source is available in this repository. Retain the source for the exact build you distribute.

## Licensing

Copyright (C) 2016-2023 Gregor Santner \<gsantner AT mailbox DOT org \>
The app is licensed GPL v3. Localization files (strings\*.xml) are licensed CC0 1.0.
For more licensing informations, see [`3rd party licenses`](/app/src/main/res/raw/licenses_3rd_party.md).

If you publish an app based on MemeTastic you MUST
* Comply with the terms of [GNU General Public License Version 3](https://www.gnu.org/licenses/gpl-3.0.html)
* Keep existing copyright notices in the app and hand out full source code on anybody's request
* Show that the app is `based on MemeTastic`. Include a link to https://github.com/gsantner/memetastic
* Show that the app is not MemeTastic but a modified/custom version, MemeTastic developers are not related to modified versions and do not endorse your product
