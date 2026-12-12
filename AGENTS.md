# Chroma Lens Android

## Versioning

The app version lives in `app/build.gradle.kts` (`versionName` and `versionCode`).

Bump it whenever a change will produce an APK the user installs:

- Before pushing user-facing changes to `main`. CI (`.github/workflows/android-apk.yml`) builds a release APK on every push to `main`, and the version is how the user tells builds apart.
- Before building locally with `just stage-apk` or `just build-apk`.

Raise `versionName` by a patch step for fixes and small changes (`0.1.2` -> `0.1.3`), or a minor step for new features, and always raise `versionCode` by 1. Put the bump in the same commit as the change. CI-only or docs-only changes do not need a bump.

## Releases

Pushes to `main` only upload the APK as the `chroma-lens-apk` workflow artifact. A GitHub Release is published only when a `v*` tag is pushed:

1. Make sure the version is bumped and committed on `main`.
2. Tag that commit with the matching version: `git tag -a v<versionName> -m "Chroma Lens <versionName>"`.
3. Push the tag: `git push origin v<versionName>`.

The tag must match `versionName`. CI then builds the APK and attaches `chroma-lens.apk` to the release, with auto-generated notes.
