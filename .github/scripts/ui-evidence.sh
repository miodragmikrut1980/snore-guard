#!/usr/bin/env bash
set -euo pipefail
./gradlew --no-daemon connectedDebugAndroidTest
mkdir -p ui-evidence
for mode in light dark; do
  for screen in monitor stats clips settings; do
    adb exec-out run-as rs.snoreguard.mvp cat "files/ui-evidence/${mode}_${screen}.png" > "ui-evidence/${mode}_${screen}.png"
    test -s "ui-evidence/${mode}_${screen}.png"
  done
done
