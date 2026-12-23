#!/usr/bin/env bash
set -euo pipefail
tag="${1:-}"
if [[ ! "$tag" =~ ^v(0|[1-9][0-9]{0,3})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})$ ]]; then
  echo "Invalid version tag; use vMAJOR.MINOR.PATCH (e.g. v1.0.0)" >&2
  exit 1
fi
major="${BASH_REMATCH[1]}"; minor="${BASH_REMATCH[2]}"; patch="${BASH_REMATCH[3]}"
code=$((major * 1000000 + minor * 1000 + patch))
if ((code < 1 || code > 2100000000)); then
  echo "Version code out of Android range" >&2
  exit 1
fi
printf 'NAILONG_VERSION_NAME=%s\nNAILONG_VERSION_CODE=%s\n' "${tag#v}" "$code"
