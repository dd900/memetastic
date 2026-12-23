# Manage MemeTastic templates

Make reusable templates without leaving the app or manually managing folders. Create → Add template offers Files (single or multiple), URL (direct HTTPS image), and Clipboard (image or confirmed URL). Android Share accepts one or more images with explicit confirmation. Keep the existing single-image editor and Edit routes available.

## Approaches
Use the approved in-app download rather than handing off to a browser. Use the existing custom templates folder and gallery index, not a second database. Only fetch on request; all other features remain offline. No webpage extraction, remote library, or sync.

## Behavior
Copy rather than move originals. Validate image data, skip byte-identical custom templates regardless of name, preserve distinct images with matching filenames, and report added/skipped/failed counts. Run work off the UI thread and refresh once per batch. Long-press a custom template to rename or confirm deletion; preserve favorites and hidden status on rename. Never modify bundled templates or source files outside the custom folder.

Keep Java 8, min SDK 14 and existing dependencies. Use single selection on devices without multi-select. Test storage independently and exercise Android entry points where available.
