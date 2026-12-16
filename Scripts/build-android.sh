#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
command -v gradle >/dev/null || { echo "Install Gradle 9.1.0 or use GitHub Actions."; exit 1; }
gradle --version
bash Scripts/test-domain.sh
gradle --no-daemon --stacktrace :app:testDebugUnitTest :app:lintRelease :app:assembleRelease :app:bundleRelease
