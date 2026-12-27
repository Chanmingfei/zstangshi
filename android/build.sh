#!/usr/bin/env bash
# 掌上唐师 v5 · COUI（Compose）构建脚本
#
# 自 v5.0.0 起改用 COUI-Kit 的框架与构建链：
#   Gradle 9.6.0（wrapper） + AGP 9.4.1 + Kotlin 2.4.20 + Compose 1.13
#   + COUI-Kit（源码模块 :coui / :coui-icons） + compileSdk 37.2 + minSdk 31
#
# 用法：bash android/build.sh [额外 gradle 参数]
# 产物：android/app/build/outputs/apk/debug/app-debug.apk
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/android"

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

sh ./gradlew :app:assembleDebug --console=plain "$@"

OUT="$ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
echo ""
echo "✅ 产出：$OUT"
ls -la "$OUT"
