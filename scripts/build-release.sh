#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -n "${KEYSTORE_FILE:-}" ]]; then
  : "${KEYSTORE_PASSWORD:?missing}" "${KEYSTORE_ALIAS:?missing}" "${KEYSTORE_ALIAS_PASSWORD:?missing}"
fi
bash ./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease :app:bundleRelease
mkdir -p dist
cp app/build/outputs/apk/debug/*.apk dist/
cp app/build/outputs/apk/release/*.apk dist/
cp app/build/outputs/bundle/release/*.aab dist/
cp app/build/outputs/mapping/release/mapping.txt dist/
(cd dist && sha256sum app-release*.apk app-release.aab > SHA256SUMS.txt)
