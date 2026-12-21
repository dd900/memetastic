# Caption rotation and independent storage

Rotate each caption about its center with a two-finger twist or a degree slider with zero reset. Preserve pinch, drag, selection, history, duplicate, recreation, saved layouts and export. Old layouts default to zero.

Settings → Storage shows independent folder pickers with paths and resets. Use pref_key__save_directory exactly, default Pictures/memetastic. Default custom templates to private files/templates. Keep both indexes private, isolated by role and directory. Folder changes switch views, not files. Keep exported memes in place.

## Approaches
The previous shared root silently created subfolders. Separate paths fit the existing Android File calls without introducing a second storage model. On upgrade, the user chose removing verified originals over keeping duplicate backups. Copy only legacy custom templates and the two app indexes, preserve layout/favorite/hidden links, verify contents and durable state before deleting each matching source. Never overwrite different files, delete directories, or sweep arbitrary folders. Handle interrupted work and unavailable storage without loss. Internal templates are removed on uninstall.
