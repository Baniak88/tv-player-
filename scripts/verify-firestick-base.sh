#!/usr/bin/env bash
set -euo pipefail
# Fire Stick TV 2.2.3 sources with the redesigned glass interface.
base=871b4d469c53b9157a57c4b795af60c079e668f2
git cat-file -e "$base^{commit}"
git diff --exit-code "$base" -- tv app/src/main
echo 'FIRESTICK_0_9_16_SOURCES_UNCHANGED'
