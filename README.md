<p align="center">
  <img src="assets/icon.svg" width="96" alt="Chroma Lens icon">
</p>

<h1 align="center">Chroma Lens for Android</h1>

<p align="center">
  <a href="https://github.com/uzuki-P/chroma-lens-android/releases/latest/download/chroma-lens.apk"><b>Download the latest APK</b></a>
  ·
  <a href="https://github.com/uzuki-P/chroma-lens-android/releases">All releases</a>
</p>

<p align="center">
  <a href="https://github.com/uzuki-P/chroma-lens-android/actions/workflows/android-apk.yml"><img src="https://github.com/uzuki-P/chroma-lens-android/actions/workflows/android-apk.yml/badge.svg" alt="Build status"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="License: GPL-3.0"></a>
</p>

Chroma Lens reveals the 1-5 step tint and luminance drift that AI diffusion and inpainting leave behind in an image. Pixels that look identical to the eye are pulled apart with four inspection modes: **Levels**, **Tolerance**, **Amplify**, and **Overlay**. It is a native Android port of the Chroma Lens web inspector, built with Kotlin, Jetpack Compose, and Material 3 Expressive.

Images are analyzed on the device. Nothing is uploaded.

## Screenshots

<p align="center">
  <img src="docs/screenshots/home.png" width="23%" alt="Home screen">
  <img src="docs/screenshots/levels.png" width="23%" alt="Levels mode revealing diffusion mottling on a white background">
  <img src="docs/screenshots/amplify.png" width="23%" alt="Amplify mode exposing an inpainted patch">
  <img src="docs/screenshots/controls.png" width="23%" alt="Inspector controls sheet">
</p>

## Install

1. Download [`chroma-lens.apk`](https://github.com/uzuki-P/chroma-lens-android/releases/latest/download/chroma-lens.apk) from the latest release.
2. Open it on your phone and allow installing from that source when Android asks.

Requires Android 10 (API 29) or newer.

## Getting images in without opening the app

- **Share sheet**: share an X/Twitter post, an image link, a web page with a preview image, or one or more images to *Inspect in Chroma Lens*.
- **Selected text**: select a link anywhere and choose *Inspect in Chroma Lens* from the text selection menu.
- **Clipboard**: copy an image or link, then tap the *Inspect clipboard* Quick Settings tile, or long-press the app icon and pick the shortcut. On Android 13+, the clipboard preview's Share button also works.

X posts resolve on-device through the public FxTwitter API, with Twitter syndication as a fallback, and download `name=orig` full-resolution photos. The longest edge is capped at 4096 px, as in the web app.

The Field guide (book icon) includes generated specimens for each artifact pattern, so you can try every mode without your own images.

## Building

| Recipe | What it does |
| --- | --- |
| `just dev` | Install and launch the debug build on the connected device |
| `just check` | Debug build plus Android Lint |
| `just stage-apk` | Signed release APK, staged in `_apk/` |
| `just build-apk` | `stage-apk`, then upload the staged copy through Gokapi |

Without `just`, run `./gradlew :app:assembleRelease`. Release builds use `keystore.properties` at the repo root when present, otherwise `~/.android/debug.keystore`.

### Releases

GitHub Actions builds the APK on every push to `main` (downloadable from the run's artifacts). Pushing a `v*` tag publishes a GitHub release with `chroma-lens.apk` attached:

```sh
git tag v0.1.1 && git push origin v0.1.1
```

The workflow signs with the `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` repository secrets.

## License

Chroma Lens is free software, licensed under the [GNU General Public License v3.0](LICENSE).
