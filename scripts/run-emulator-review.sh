#!/usr/bin/env bash
set -euo pipefail
apk=$1
output=$2
device=$3
mkdir -p "$output"
status=0
if [[ "${LIVE_WORKFLOW_REVIEW:-false}" == true ]]; then
    reports=androidApp/build/test-results/testDebugUnitTest
    python3 -B scripts/roadmap/measurement/test_lab.py
    adb -s emulator-5574 shell wm user-rotation free
    adb -s emulator-5574 shell settings put system font_scale 1.0
    adb -s emulator-5574 shell cmd uimode night no
    if python3 -B scripts/roadmap/measurement/lab.py --revision "$(git rev-parse HEAD)" --apk "$apk" \
        --migrations "$reports/TEST-com.enfold.studio.MigrationTest.xml" > "$output/lab.json" &&
        python3 -B scripts/roadmap/measurement/lab.py --verify "$output/lab.json"; then
        python3 -B scripts/roadmap/measurement/draft.py > "$output/draft-restart.json" || status=1
    else
        status=1
    fi
fi
python3 -B scripts/capture-emulator-screenshots.py "$apk" "$output" "$device" || status=1
exit "$status"
