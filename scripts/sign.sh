#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_HOME:?}" "${OPENLIST_KEY:?}" "${OPENLIST_PASS:?}"
tools="$ANDROID_HOME/build-tools/35.0.0"
mkdir -p build
apk=build/OpenList.apk
"$tools/apksigner" sign --ks "$OPENLIST_KEY" --ks-pass env:OPENLIST_PASS --ks-key-alias openlist --out "$apk" app/build/outputs/apk/release/app-release-unsigned.apk
"$tools/apksigner" verify --verbose --print-certs "$apk"
"$tools/zipalign" -c -P 16 4 "$apk"
"$tools/aapt" dump permissions "$apk" > build/permissions.txt
if grep -q 'android.permission.INTERNET' build/permissions.txt; then exit 1; fi
(cd build && sha256sum OpenList.apk > OpenList.apk.sha256)
