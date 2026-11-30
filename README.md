# OmniSense — Android Physics & Spectrum Instrumentation Lab

OmniSense is a deterministic Android sensor, speed, kinematics, and multi-protocol nearby device radar application built with Jetpack Compose and real hardware APIs.

## Building an APK with GitHub Actions

This repository includes a ready-to-run workflow at `.github/workflows/build-apk.yml`.

1. Push the repository to GitHub (on `main` or `master`), or open the **Actions** tab and click **Build OmniSense APK** → **Run workflow**.
2. Wait for the **Build & Package Android APK** job to finish (it runs unit tests and builds the APK).
3. Download **`OmniSense-Debug-APK`** from the **Artifacts** section at the bottom of the workflow run, unzip it, and install `OmniSense-debug.apk` on your Android device.

### Optional: Signed Release APK & GitHub Releases

To also generate a signed `OmniSense-release.apk`, add these repository secrets under **Settings → Secrets and variables → Actions**:

- `RELEASE_KEYSTORE_BASE64`: Base64-encoded `.jks` keystore containing key alias `upload`
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password for alias `upload`

Pushing a tag such as `v1.0.0` automatically attaches the built `.apk` files to a GitHub Release.
