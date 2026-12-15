#!/usr/bin/env bash
set -euo pipefail
# Keep the target installed after instrumentation; connectedDebugAndroidTest
# may uninstall both APKs before evidence can be collected.
./gradlew --no-daemon assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm path rs.devlab.snoreguard.debug
# Grant runtime permissions before capturing the four application screens.
# Otherwise first-launch Permission Center overlays each tab and duplicates evidence.
adb shell pm grant rs.devlab.snoreguard.debug android.permission.RECORD_AUDIO
adb shell pm grant rs.devlab.snoreguard.debug android.permission.POST_NOTIFICATIONS
mkdir -p ui-evidence
adb shell am instrument -w -r rs.devlab.snoreguard.debug.test/androidx.test.runner.AndroidJUnitRunner | tee ui-evidence/instrumentation.txt
grep -Eq 'OK \([1-9][0-9]* tests?\)' ui-evidence/instrumentation.txt
! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED' ui-evidence/instrumentation.txt
for mode in light dark; do
  for screen in monitor stats clips settings; do
    adb exec-out run-as rs.devlab.snoreguard.debug cat "files/ui-evidence/${mode}_${screen}.png" > "ui-evidence/${mode}_${screen}.png"
  done
done
python3 - <<'PY'
from pathlib import Path
import struct, zlib, hashlib
files = sorted(Path('ui-evidence').glob('*.png'))
assert len(files) == 8, files
hashes = set()
for p in files:
    data = p.read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n', p
    pos = 8
    pixels = bytearray()
    ended = False
    while pos + 12 <= len(data):
        n, kind = struct.unpack_from('>I4s', data, pos)
        chunk = data[pos+8:pos+8+n]
        assert len(chunk) == n
        assert zlib.crc32(kind + chunk) == struct.unpack_from('>I', data, pos+8+n)[0], p
        if kind == b'IHDR':
            w,h = struct.unpack_from('>II', chunk)
            assert w >= 320 and h >= 480, p
        if kind == b'IDAT': pixels.extend(chunk)
        pos += 12+n
        if kind == b'IEND':
            ended = True
            break
    assert ended and pixels and pos == len(data), p
    raw = zlib.decompress(pixels)
    assert len(set(raw)) > 16, p
    hashes.add(hashlib.sha256(raw).hexdigest())
    print(p, w, h, len(data))
assert len(hashes) == 8, 'Duplicate screenshot content'
PY
