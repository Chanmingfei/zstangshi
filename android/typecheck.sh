#!/usr/bin/env bash
# 只做 Kotlin 编译检查（不打包），改完代码先跑这个。
# 用法：bash android/typecheck.sh [standard|harmony|all]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/android"

FLAVOR="${1:-all}"
case "$FLAVOR" in
  standard) TASKS=(":app:compileStandardDebugKotlin") ;;
  harmony)  TASKS=(":app:compileHarmonyDebugKotlin") ;;
  all)      TASKS=(":app:compileStandardDebugKotlin" ":app:compileHarmonyDebugKotlin") ;;
  *) echo "用法：bash android/typecheck.sh [standard|harmony|all]"; exit 1 ;;
esac

if [ -z "${JAVA_HOME:-}" ]; then
  for d in "C:/Program Files/Zulu/zulu-25" "/c/Program Files/Zulu/zulu-25"; do
    if [ -x "$d/bin/java" ] || [ -x "$d/bin/java.exe" ]; then export JAVA_HOME="$d"; break; fi
  done
fi
: "${JAVA_HOME:?未找到 JDK 25}"

PROXY="${HTTPS_PROXY:-${https_proxy:-${HTTP_PROXY:-${http_proxy:-}}}}"
if [ -n "$PROXY" ]; then
  hp="${PROXY#*://}"; hp="${hp%%/*}"; ph="${hp%%:*}"; pp="${hp##*:}"
  case "$pp" in ''|*[!0-9]*) pp=80 ;; esac
  export GRADLE_OPTS="${GRADLE_OPTS:-} -Dhttps.proxyHost=$ph -Dhttps.proxyPort=$pp -Dhttp.proxyHost=$ph -Dhttp.proxyPort=$pp"
fi

sh ./gradlew "${TASKS[@]}" --console=plain
