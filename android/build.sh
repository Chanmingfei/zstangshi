#!/usr/bin/env bash
# 掌上唐师 v5 · COUI（Compose）构建脚本
#
# 自 v5.0.0 起改用 COUI-Kit 的框架与构建链：
#   Gradle 9.6.0（wrapper） + AGP 9.4.1 + Kotlin 2.4.20 + Compose 1.13
#   + COUI-Kit（源码模块 :coui / :coui-icons） + compileSdk 37.2 + minSdk 31
#
# 自 v5.0.4 起分两个渠道（productFlavor「edition」）：
#   standard = 普通安卓标准版（version.properties）
#   harmony  = 鸿蒙专版（harmony-version.properties，应用名「掌上唐师·鸿蒙版」，独立签名）
#
# 用法：bash android/build.sh [standard|harmony|all] [额外 gradle 参数]
#   不带渠道名默认 all（两个包都出）。
# 产物：
#   android/app/build/outputs/apk/standard/debug/app-standard-debug.apk
#   android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/android"

FLAVOR="all"
GRADLE_ARGS=()
for a in "$@"; do
  case "$a" in
    standard|harmony|all) FLAVOR="$a" ;;
    *) GRADLE_ARGS+=("$a") ;;
  esac
done

# ---- JDK 25（Gradle 9 / AGP 9 基线）----
if [ -z "${JAVA_HOME:-}" ]; then
  for d in "C:/Program Files/Zulu/zulu-25" "/c/Program Files/Zulu/zulu-25"; do
    if [ -x "$d/bin/java" ] || [ -x "$d/bin/java.exe" ]; then export JAVA_HOME="$d"; break; fi
  done
fi
: "${JAVA_HOME:?未找到 JDK 25（Gradle 9 / AGP 9 需要），请设置 JAVA_HOME}"

# ---- 可选：从环境变量透传代理给 Gradle（JVM 不读 HTTPS_PROXY）----
PROXY="${HTTPS_PROXY:-${https_proxy:-${HTTP_PROXY:-${http_proxy:-}}}}"
if [ -n "$PROXY" ]; then
  hp="${PROXY#*://}"; hp="${hp%%/*}"; ph="${hp%%:*}"; pp="${hp##*:}"
  case "$pp" in ''|*[!0-9]*) pp=80 ;; esac
  export GRADLE_OPTS="${GRADLE_OPTS:-} -Dhttps.proxyHost=$ph -Dhttps.proxyPort=$pp -Dhttp.proxyHost=$ph -Dhttp.proxyPort=$pp"
fi

TASKS=()
case "$FLAVOR" in
  standard) TASKS=(":app:assembleStandardDebug") ;;
  harmony)  TASKS=(":app:assembleHarmonyDebug") ;;
  all)      TASKS=(":app:assembleStandardDebug" ":app:assembleHarmonyDebug") ;;
esac

if [ "${#GRADLE_ARGS[@]}" -gt 0 ]; then
  sh ./gradlew "${TASKS[@]}" --console=plain "${GRADLE_ARGS[@]}"
else
  sh ./gradlew "${TASKS[@]}" --console=plain
fi

echo ""
if [ "$FLAVOR" = "standard" ] || [ "$FLAVOR" = "all" ]; then
  OUT="$ROOT/android/app/build/outputs/apk/standard/debug/app-standard-debug.apk"
  echo "✅ 标准版产出：$OUT"
  ls -la "$OUT"
fi
if [ "$FLAVOR" = "harmony" ] || [ "$FLAVOR" = "all" ]; then
  OUT="$ROOT/android/app/build/outputs/apk/harmony/debug/app-harmony-debug.apk"
  echo "✅ 鸿蒙版产出：$OUT"
  ls -la "$OUT"
fi
