#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT HUP INT TERM
find common-hook/src/main/java -name '*.java' -print > "$OUT/sources"
javac --release 17 -d "$OUT" @"$OUT/sources" tests/CommonHookSafetyTest.java tests/ApkInventoryTest.java tests/HookRepairEngineTest.java tests/VerifiedResolutionTest.java
java -cp "$OUT" com.yagay.ydouyin.CommonHookSafetyTest
java -cp "$OUT" com.yagay.hook.HookRepairEngineTest
java -cp "$OUT" com.yagay.hook.VerifiedResolutionTest
