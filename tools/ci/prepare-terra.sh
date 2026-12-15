#!/usr/bin/env bash
set -euo pipefail
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?SDK required}}"
manager="$(find "$sdk/cmdline-tools" -type f -name sdkmanager -print | sort -V | tail -n1)"
if [[ ! -f "$sdk/ndk/27.2.12479018/source.properties" || ! -x "$sdk/cmake/3.22.1/bin/cmake" ]]; then
  bash "$manager" --sdk_root="$sdk" "ndk;27.2.12479018" "cmake;3.22.1"
fi
cmake -S app/src/main/cpp -B "$RUNNER_TEMP/terra-host" -DCMAKE_BUILD_TYPE=Release -G Ninja
cmake --build "$RUNNER_TEMP/terra-host" --target terraroll -j 2
test -f "$RUNNER_TEMP/terra-host/libterraroll.so"
echo "TERRA_NATIVE_TEST_LIB=$RUNNER_TEMP/terra-host" >> "$GITHUB_ENV"
