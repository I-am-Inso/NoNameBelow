#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
KOTLINC="${KOTLINC:-kotlinc}"
KOTLIN_LIB="${KOTLIN_LIB:-$(dirname "$(dirname "$(command -v "$KOTLINC")")")/lib}"
COROUTINES="$KOTLIN_LIB/kotlinx-coroutines-core-jvm.jar"
OUT="${TMPDIR:-/tmp}/no-name-below-core-tests.jar"
"$KOTLINC" \
  "$ROOT/app/src/main/java/com/nonamebelow/bot/AppConfiguration.kt" \
  "$ROOT/app/src/main/java/com/nonamebelow/bot/platform/ScreenFrame.kt" \
  "$ROOT/app/src/main/java/com/nonamebelow/bot/platform/InputController.kt" \
  "$ROOT/app/src/main/java/com/nonamebelow/bot/platform/NormalizedPoint.kt" \
  "$ROOT/app/src/main/java/com/nonamebelow/bot/platform/DisplayCoordinateMapper.kt" \
  "$ROOT/app/src/main/java/com/nonamebelow/bot/platform/CaptureLifecyclePolicy.kt" \
  "$ROOT/app/src/main/java/com/nonamebelow/bot/validation/ValidationStateReducer.kt" \
  "$ROOT/app/src/test/java/com/nonamebelow/bot/ProjectBaselineTest.kt" \
  "$ROOT/app/src/test/java/com/nonamebelow/bot/platform/PlatformContractTest.kt" \
  "$ROOT/app/src/test/java/com/nonamebelow/bot/platform/CaptureLifecyclePolicyTest.kt" \
  "$ROOT/app/src/test/java/com/nonamebelow/bot/platform/NormalizedCoordinatesTest.kt" \
  "$ROOT/app/src/test/java/com/nonamebelow/bot/validation/ValidationStateTest.kt" \
  -cp "$COROUTINES" -include-runtime -d "$OUT"
java -cp "$OUT:$COROUTINES" com.nonamebelow.bot.ProjectBaselineTest
java -cp "$OUT:$COROUTINES" com.nonamebelow.bot.platform.PlatformContractTest
java -cp "$OUT:$COROUTINES" com.nonamebelow.bot.platform.CaptureLifecyclePolicyTest
java -cp "$OUT:$COROUTINES" com.nonamebelow.bot.platform.NormalizedCoordinatesTest
java -cp "$OUT:$COROUTINES" com.nonamebelow.bot.validation.ValidationStateTest
