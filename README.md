# Bastet

A personal Android music player for a music collector, in a winter style.

## Fedora / Linux desktop
The standalone desktop app is in `desktop/` and does not change the Android build. It scans local music folders, plays through `mpv`, and keeps favorites, notes, playlists, listening history, and preferences on-device. It also includes artist and album pages, Wrapped, album of the day, a sleep timer, discography gaps, themed fonts and sounds, and backup/restore. Backups use Bastet's Android-compatible format for moving collection data between editions.

Install `mpv` on Fedora, then install the RPM from the repository's Actions build artifact. To build locally, use JDK 17+, Gradle 8.10+, and `rpmbuild`:

```sh
cd desktop
gradle packageRpm
```

The RPM is created under `desktop/build/compose/binaries/main/rpm/`. Select your music folders in Settings after launching Bastet. The app does not copy or modify music files.

## Install
Open **Releases** on this repository, download `bastet.apk` from the latest one and open it on your phone.

## Now
Artists, all albums, discography pages, now-playing screen with high-resolution album art, music folder selection, background playback, personal notes on songs/artists/albums, favorite songs and artists, and editable playlists.

## Next
Liner notes, ratings and collector stats.

## Also in Bastet
Backup and restore, Bastet Wrapped, album of the day, sleep timer, missing-album lists and optional theme-matched interface sounds.

## Credits
Developed by Yahya and Claude. Fonts: Cormorant Garamond, IM Fell English and Fraunces, under the SIL Open Font License (see `licenses/`).
