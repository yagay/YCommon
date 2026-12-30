#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
test "$SDK" = "$1"
if [ "$SDK" = "29" ]; then sh tests/run-api29-smoke.sh; else
    adb install -r common-build/compat-smoke/build/outputs/apk/debug/compat-smoke-debug.apk
fi
result=$(adb shell am instrument -w com.yagay.common.smoke/com.yagay.common.smoke.WindowInsetsInstrumentation | tr -d '\r')
printf '%s\n' "$result"
printf '%s\n' "$result" | grep -qx 'INSTRUMENTATION_RESULT: windowInsets=PASS'
printf '%s\n' "$result" | grep -qx 'INSTRUMENTATION_CODE: -1'
compose=$(adb shell am instrument -w com.yagay.common.smoke/com.yagay.common.smoke.ComposeUiInstrumentation | tr -d '\r')
printf '%s\n' "$compose"
printf '%s\n' "$compose" | grep -qx 'INSTRUMENTATION_RESULT: composeUi=PASS'
printf '%s\n' "$compose" | grep -qx 'INSTRUMENTATION_CODE: -1'
