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
# 用法：bash android/build.sh [standard|harmony|all] [--release|--debug] [--check] [--online] [额外 gradle 参数]
#   不带渠道名默认 all（两个包都出）；--release 出 R8 压缩后的发布包。
#   --check   只编译 Kotlin（不打包），改代码快速查错用，约 5~8 秒。
#   默认离线构建（--offline）：避免全局失效代理拖慢/卡住；需要拉新依赖时加 --online。
# 产物（debug 默认 / --release 时）：
#   android/app/build/outputs/apk/standard/{debug,release}/app-standard-{debug,release}.apk
#   android/app/build/outputs/apk/harmony/{debug,release}/app-harmony-{debug,release}.apk
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT/android"

FLAVOR="all"
BUILD_TYPE="debug"
CHECK_ONLY=0
OFFLINE=1
GRADLE_ARGS=()
for a in "$@"; do
  case "$a" in
    standard|harmony|all) FLAVOR="$a" ;;
    --release) BUILD_TYPE="release" ;;
    --debug) BUILD_TYPE="debug" ;;
    --check) CHECK_ONLY=1 ;;
    --online) OFFLINE=0 ;;
    --offline) OFFLINE=1 ;;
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
if [ "$CHECK_ONLY" = "1" ]; then
  # 快速语法/编译检查：只编 Kotlin，不做 dex/资源/打包
  case "$FLAVOR" in
    standard) TASKS=(":app:compileStandardDebugKotlin") ;;
    harmony)  TASKS=(":app:compileHarmonyDebugKotlin") ;;
    all)      TASKS=(":app:compileStandardDebugKotlin" ":app:compileHarmonyDebugKotlin") ;;
  esac
else
  case "$FLAVOR" in
    standard) TASKS=(":app:assembleStandard${BUILD_TYPE^}") ;;
    harmony)  TASKS=(":app:assembleHarmony${BUILD_TYPE^}") ;;
    all)      TASKS=(":app:assembleStandard${BUILD_TYPE^}" ":app:assembleHarmony${BUILD_TYPE^}") ;;
  esac
fi

if [ "$OFFLINE" = "1" ]; then
  GRADLE_ARGS+=("--offline")
else
  # 本机 ~/.gradle/gradle.properties 里有过期代理配置，联网时强制直连（此前验证可用）
  case " ${GRADLE_ARGS[*]:-} " in
    *nonProxyHosts*) ;;
    *) GRADLE_ARGS+=("-Dhttps.nonProxyHosts=*" "-Dhttp.nonProxyHosts=*") ;;
  esac
fi

if [ "${#GRADLE_ARGS[@]}" -gt 0 ]; then
  sh ./gradlew "${TASKS[@]}" --console=plain "${GRADLE_ARGS[@]}"
else
  sh ./gradlew "${TASKS[@]}" --console=plain
fi

if [ "$CHECK_ONLY" = "1" ]; then
  echo ""
  echo "✅ Kotlin 编译检查通过（未打包）"
  exit 0
fi

echo ""
if [ "$FLAVOR" = "standard" ] || [ "$FLAVOR" = "all" ]; then
  OUT="$ROOT/android/app/build/outputs/apk/standard/$BUILD_TYPE/app-standard-$BUILD_TYPE.apk"
  echo "✅ 标准版产出：$OUT"
  ls -la "$OUT"
fi
if [ "$FLAVOR" = "harmony" ] || [ "$FLAVOR" = "all" ]; then
  OUT="$ROOT/android/app/build/outputs/apk/harmony/$BUILD_TYPE/app-harmony-$BUILD_TYPE.apk"
  echo "✅ 鸿蒙版产出：$OUT"
  ls -la "$OUT"
fi
