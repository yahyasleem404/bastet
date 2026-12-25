# Bastet signing-key and release migration

## Security decision

The repository previously contained `app/debug.keystore` and explicitly used it to sign APKs. That key was publicly accessible and must be treated as compromised.

**Bastet will establish a new signing identity. We will not use APK Signature Scheme v3/v3.1 rotation as the recovery plan.** Rotation can preserve update compatibility, but the old private key is the authority that signs the successor lineage. Because the old key is public, another party could create a competing lineage. A successful rotation would therefore not restore an uncontested trust root.

Existing installations signed with the old certificate require a one-time clean reinstall. Android does not ordinarily accept an APK signed by an unrelated certificate as an update to an installed app.

## Current containment

- The current source tree no longer contains the exposed keystore; local keystore files are ignored. This does not erase the key from Git history, existing clones, caches, or previously published APKs.
- CI builds are development/debug artifacts only and do not publish GitHub Releases.
- The dedicated v0.2 production workflow is manually triggered, requires an explicit confirmation string, uses a separate `production` GitHub Environment, grants `contents: write` only to the release job, verifies the APK with `apksigner`, and publishes the APK plus SHA-256 checksum as the latest release.
- The workflow uses the new key supplied through GitHub Actions secrets. It does not contain or generate a private signing key.

Until the migration is complete, do not install CI debug artifacts over an existing Bastet installation.

## Data migration

Backup format version 2 includes:
- collection data, listening history, and song identity map;
- supported values in the main `bastet` SharedPreferences file, including Home/navigation configuration and custom palette values;
- podcast subscriptions, episode metadata, auto-download preferences, played state, and saved episode positions;
- saved music/podcast queue, current queue index, playback position, shuffle state, and repeat mode.

Version-1 backups remain supported for the data they contain. They cannot recreate podcast subscriptions or playback state that was never exported.

Podcast progress is written to the podcast database during playback snapshots and restored when an episode is played. Podcast queue entries are exported using their remote feed audio URL rather than an app-private download path.

**Downloaded podcast audio files are not included.** They live in app-private storage and will be removed by uninstall; users must download those episodes again. Music is not copied into the backup; it remains in shared media storage, but media permission must be granted again. Folder filters and SAF folder grants must be checked after reinstall; users may need to reselect folders.

Instrumentation tests cover podcast subscription/progress round-tripping, exclusion of private download paths, and playback snapshot validation. The emulator CI attempt did not complete the instrumentation suite, so those tests are not currently CI-verified. The user has reported that a device restore completed successfully, but that does not replace a documented clean uninstall/reinstall rehearsal covering every data type and permission.

## Release-key handling

The release workflow and local setup instructions are in [PRODUCTION_SIGNING_SETUP.md](PRODUCTION_SIGNING_SETUP.md).

1. Generate the production signing key locally on a trusted machine. Keep secure offline backups. Never put the keystore, passwords, or private key in the repository, issue tracker, chat, or build logs.
2. Add the four documented `BASTET_RELEASE_*` GitHub Actions repository secrets.
3. Create the GitHub Environment named `production` and configure required reviewers where available.
4. Manually trigger **Publish Bastet 0.2** from branch `release/0.2`, entering the confirmation phrase `publish-v0.2`.
5. Compare the APK certificate SHA-256 fingerprint printed by `apksigner` with the fingerprint recorded locally when the key was generated.
6. Download the APK and checksum, verify the checksum, install on a test device, and exercise backup/restore and core playback before announcing the release.

## Current status

The v0.2 release workflow and signing configuration are committed on `release/0.2`. **No production signing key or GitHub secret has been created or configured by the assistant. No release has been published.** The workflow cannot complete until the owner configures the secrets and production environment. Instrumentation CI has not passed, and a complete real-device uninstall/reinstall rehearsal remains outstanding. Do not announce the release or ask other users to uninstall until the signed APK is verified and migration limitations are clearly communicated.
