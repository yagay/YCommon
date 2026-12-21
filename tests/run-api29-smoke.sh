#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 29
adb install -r common-build/compat-smoke/build/outputs/apk/debug/compat-smoke-debug.apk
result=$(adb shell am instrument -w com.yagay.common.smoke/com.yagay.common.smoke.Api29Instrumentation | tr -d '\r')
printf '%s\n' "$result"
printf '%s\n' "$result" | grep -qx 'INSTRUMENTATION_RESULT: api29=PASS'
printf '%s\n' "$result" | grep -qx 'INSTRUMENTATION_CODE: -1'
