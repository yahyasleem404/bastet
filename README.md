# Bastet

A personal Android music player for a music collector, in a winter style.

## Install

**New automated public releases are temporarily paused** while Bastet establishes a new app-signing identity and prepares a safe data migration.

For testing, download the `bastet-debug-apk` artifact from a successful run in the repository's GitHub Actions tab. CI artifacts are short-lived development builds, not a stable release channel. Their signing identity is runner-local and they are not suitable for upgrading an existing installation.

If you already have Bastet installed from an earlier public APK, do not install a CI artifact over it and do not uninstall Bastet yet. The old signing key was publicly exposed. A one-time clean reinstall will be required, but the backup/restore flow must first be expanded and tested. See [docs/RELEASE_SIGNING_MIGRATION.md](docs/RELEASE_SIGNING_MIGRATION.md) for the security decision and current data-migration gaps.

## Now

Artists, all albums, discography pages, now-playing screen with high-resolution album art, music folder selection, background playback, personal notes on songs/artists/albums, favorite songs and artists, and editable playlists.

## Next

Liner notes, ratings and collector stats.

## Also in Bastet

Backup and restore, Bastet Wrapped, album of the day, sleep timer, missing-album lists and optional theme-matched interface sounds.

## Credits

Developed by Yahya and Claude. Fonts: Cormorant Garamond, IM Fell English and Fraunces, under the SIL Open Font License (see `licenses/`).
