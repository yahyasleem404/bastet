# Bastet 0.2 production signing setup

The v0.2 release workflow is implemented, but it cannot run successfully until the owner creates a new signing key and configures the GitHub Actions secrets. **Do this on a trusted local machine. Never send the keystore or passwords through chat, email, issues, or commits.**

## 1. Generate the new key locally

Install a JDK that provides `keytool`, then run:

```bash
keytool -genkeypair -v \
  -keystore bastet-release.jks \
  -alias bastet-release \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

Choose strong, unique passwords. Record the alias and passwords in a reputable password manager. Keep at least one encrypted offline backup of the keystore. Loss of this key means future updates signed under this identity cannot be produced.

Inspect the certificate locally:

```bash
keytool -list -v -keystore bastet-release.jks -alias bastet-release
```

Record the SHA-256 certificate fingerprint somewhere secure so you can compare it with the release workflow's `apksigner` output.

## 2. Encode the keystore

On Linux:

```bash
base64 -w 0 bastet-release.jks > bastet-release.jks.base64
```

The base64 file contains the private keystore in reversible form. Treat it as a secret; do not commit it or share it.

## 3. Add GitHub Actions repository secrets

Open the repository's **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret | Value |
|---|---|
| `BASTET_RELEASE_KEYSTORE_BASE64` | Entire contents of `bastet-release.jks.base64` |
| `BASTET_RELEASE_STORE_PASSWORD` | Keystore password |
| `BASTET_RELEASE_KEY_ALIAS` | `bastet-release` (or the alias you chose) |
| `BASTET_RELEASE_KEY_PASSWORD` | Key password |

Do not put these values in GitHub Variables; use Secrets.

## 4. Protect the production environment

Open **Settings → Environments → New environment**, create an environment named `production`, and configure required reviewers if the repository plan supports them. The release job references this environment, so its protection rules gate access to the signing secrets and publishing job.

Review repository Actions permissions and ensure workflows are not granted unnecessary write permissions.

## 5. Publish v0.2

After confirming the branch and secrets:

1. Open **Actions → Publish Bastet 0.2 → Run workflow**.
2. Select branch `release/0.2`.
3. Enter exactly `publish-v0.2` in the confirmation field.
4. Review the run. It builds the release APK, verifies the signature with `apksigner`, prints the certificate fingerprint, computes a SHA-256 checksum, and publishes GitHub Release `v0.2` as the latest release.

The workflow fails closed if the keystore secret is missing or the APK cannot be signed and verified. It does not use the old exposed key.

## 6. Before announcing the release

- Compare the workflow's signer SHA-256 fingerprint with the locally recorded certificate fingerprint.
- Download the APK and checksum from the release and verify the checksum.
- Install it cleanly on a test device, restore a backup, and test core playback and media access.
- Confirm the release APK's signer matches the expected new certificate.
- Keep the keystore and its offline backup secure for the lifetime of the app.

The new certificate is intentionally unrelated to the old exposed certificate. Existing installations signed with the old key cannot be upgraded in place; the one-time uninstall/reinstall and backup/restore migration must be clearly communicated.
