app_id := "chroma-lens"
android_release_task := ":app:assembleRelease"
apk_output := "app/build/outputs/apk/release/app-release.apk"

# List available recipes.
default:
    @just --list

# Build, install, and launch the debug app on the connected Android device.
dev:
    ./gradlew :app:installDebug
    adb shell monkey -p com.chromalens.app -c android.intent.category.LAUNCHER 1

# Build the debug APK and run Android Lint.
check:
    ./gradlew :app:assembleDebug :app:lintDebug

# Build the signed release APK and stage a timestamped copy in _apk/.
stage-apk:
    #!/usr/bin/env bash
    set -euo pipefail
    ./gradlew {{android_release_task}}
    ver="$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)"
    bash scripts/stage-artifact '{{apk_output}}' '{{app_id}}' "$ver" _apk

# Wait for the GitHub Actions APK build of the pushed HEAD, save it in _apk/, and share it via Gokapi.
[linux]
ci-apk:
    bash scripts/ci-apk

# Build and stage the release APK, then upload the staged copy via Gokapi.
build-apk: stage-apk
    #!/usr/bin/env bash
    set -euo pipefail
    ver="$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts | head -1)"
    staged="$(ls -t _apk/{{app_id}}-${ver}_*.apk | head -1)"
    ~/docker/files/bin/share "$(pwd)/$staged"
