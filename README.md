# Chroma Lens for Android

Native Android port of the Chroma Lens web inspector (`../chroma-lens`). It reveals 1-5 step tint and luminance drift that AI diffusion and inpainting leave behind, using four modes: Levels, Tolerance, Amplify, and Overlay. Kotlin, Jetpack Compose, and Material 3 Expressive.

## Getting images in without opening the app

- **Share sheet**: share an X/Twitter post, an image link, a web page with a preview image, or one or more images to *Inspect in Chroma Lens*.
- **Selected text**: select a link anywhere and choose *Inspect in Chroma Lens* from the text selection menu.
- **Clipboard**: copy an image or link, then tap the *Inspect clipboard* Quick Settings tile, or long-press the app icon and pick the shortcut. On Android 13+, the clipboard preview's Share button also works.

X posts resolve on-device through the public FxTwitter API, with Twitter syndication as a fallback, and download `name=orig` full-resolution photos. Images are analyzed locally. The longest edge is capped at 4096 px, as in the web app.

## Commands

| Recipe | What it does |
| --- | --- |
| `just dev` | Install and launch the debug build on the connected device |
| `just check` | Debug build plus Android Lint |
| `just stage-apk` | Signed release APK, staged in `_apk/` |
| `just build-apk` | `stage-apk`, then upload the staged copy through Gokapi |

Release builds use `keystore.properties` at the repo root when present, otherwise `~/.android/debug.keystore`.
