# Bastet signing-key and release migration

## Security decision

The repository previously contained `app/debug.keystore` and explicitly used it to sign APKs. That key was publicly accessible and must be treated as compromised.

**Bastet will establish a new signing identity. We will not use APK Signature Scheme v3/v3.1 rotation as the recovery plan.** Rotation can preserve update compatibility, but the old private key is the authority that signs the successor lineage. Because the old key is public, another party could create a competing lineage. A successful rotation would therefore not restore an uncontested trust root.

Existing installations signed with the old certificate will require a one-time clean reinstall. Android does not ordinarily accept an APK signed by an unrelated certificate as an update to an installed app.

## Current containment

The CI workflow has been changed to:
- build debug APKs for pushes to `main` and manual runs;
- upload the APK as a short-lived GitHub Actions artifact for testing;
- grant the workflow only `contents: read`;
- stop creating or updating public GitHub Releases automatically.

The committed keystore has been removed from the current source tree, and local keystore files are ignored. **This does not erase the key from Git history, existing clones, caches, or previously published APKs.** Removing a file from the latest commit does not revoke a signing key.

Until the migration is complete, do not install CI debug artifacts over an existing Bastet installation. Their runner-local signing key is not stable and they are not a release channel.

## Data migration: implementation in progress

Backup format version 2 now includes:
- the existing collection data, listening history, and song identity map;
- all supported values in the main `bastet` SharedPreferences file, including Home/navigation configuration and custom palette values;
- podcast subscriptions, episode metadata, auto-download preferences, played state, and saved episode positions;
- the saved music/podcast queue, current queue index, playback position, shuffle state, and repeat mode.

Version-1 backups remain supported. They restore the data they contain; they cannot recreate podcast subscriptions or playback state that was never exported.

Podcast progress is now written to the podcast database during playback snapshots and restored when an episode is played. Podcast queue entries are exported using their remote feed audio URL rather than an app-private download path.

**Downloaded podcast audio files are not included.** They live in app-private storage and will be removed by uninstall. Users must download those episodes again after migration. Music is not copied into the backup; it remains in shared media storage, but the app must be granted media permission again and folder filters must be checked after reinstall.

The new instrumentation tests cover podcast subscription/progress round-tripping, exclusion of private download paths, and playback snapshot schema validation. CI must pass these tests before the backup format can be considered migration-ready. A successful JSON export alone is not proof that a user's backup is usable; a real-device export/uninstall/reinstall/restore rehearsal is still required.

**Do not ask users to uninstall yet.** The migration UI and real-device rehearsal must be completed before announcing the one-time reinstall.

## Migration sequence after backup work is verified

1. Publish a migration build signed with the new production key only after the data migration tests pass.
2. Ask users to create a fresh Bastet backup and verify that the file exists in a location they can access after uninstalling.
3. Clearly list any data that will need to be recreated or downloaded again.
4. Have users uninstall the old Bastet installation, install the new signed APK, and grant media permission again. Verify the restored folder filters and ask users to reselect folders if they no longer match.
5. Restore the backup and verify favorites, playlists, notes, settings, listening history, and every additional state explicitly covered by the tested backup format.
6. Confirm the installed APK's certificate with `apksigner verify --print-certs` and verify future upgrades using the new certificate.

This is a clean installation, not an in-place update. Do not change the application ID merely to work around the certificate mismatch unless a separate product decision is made to support parallel installations.

## Release-key handling

1. Generate the new production signing key locally on a trusted machine. Keep secure offline backups. Never put the keystore, passwords, or private key in the repository, issue tracker, chat, or build logs.
2. Add these GitHub Actions repository secrets through GitHub's Settings UI:
   - `BASTET_RELEASE_KEYSTORE_BASE64`: base64-encoded keystore bytes;
   - `BASTET_RELEASE_STORE_PASSWORD`;
   - `BASTET_RELEASE_KEY_ALIAS`;
   - `BASTET_RELEASE_KEY_PASSWORD`.
3. Implement a separate, manually triggered release workflow that signs with those secrets. Grant `contents: write` only to the release job. Require a deliberate version/tag and human approval before publishing.
4. Verify the APK certificate with `apksigner verify --print-certs`, install it cleanly, test backup/restore, and confirm that a subsequent APK signed with the new certificate updates successfully.
5. Do not resume public publishing until the release and migration checks pass.

## Current status

No production signing key or GitHub secret has been created. The public release workflow is disabled by the proposed branch changes, but that containment does not take effect on the default branch until this pull request is merged. Backup format v2 and initial instrumentation tests are implemented on this branch; they are not yet validated by CI or a real-device migration rehearsal. No user should uninstall or migrate based on this document until those checks and release-signing setup are complete.
