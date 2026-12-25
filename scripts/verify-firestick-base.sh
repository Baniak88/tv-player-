#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.3.0 sources with the redesigned glass interface.
base=45848cb3bc8819f16c01911bec8e8f8b0048e0be
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
