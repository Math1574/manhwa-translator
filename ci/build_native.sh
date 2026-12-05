#!/usr/bin/env bash
# Petites bibliothèques natives de l'application (priorité du GPU pour le modèle de traduction, voir app/native/gpuprio) : essai sur l'ordinateur, puis compilation
# avec le NDK pour les architectures demandées, dans app/src/main/jniLibs (embarquées par Gradle). Usage : ci/build_native.sh arm64-v8a,x86_64
set -euo pipefail
ABIS="${1:-arm64-v8a}"
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SRC="$ROOT/app/native/gpuprio"
OUT="$ROOT/app/src/main/jniLibs"

echo "== essai du calque sur l'ordinateur"
bash "$SRC/hosttest/run.sh"
cc -std=c11 -Wall -Wextra -Werror -O2 -o /tmp/mtcl_props_test "$SRC/props_test.c" && /tmp/mtcl_props_test | tail -1

NDK="${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}}"
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then
  # sinon, le plus récent installé avec le SDK
  NDK=$(ls -d "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/nonexistent}}"/ndk/* 2>/dev/null | sort -V | tail -1 || true)
fi
[ -n "$NDK" ] && [ -d "$NDK" ] || { echo "::error::NDK introuvable"; exit 1; }
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
echo "== NDK : $NDK"
API=26
CFLAGS="-std=c11 -O2 -fPIC -fvisibility=hidden -Wall -Wextra -Werror"
# pages de 16 Ko (Android 15 et suivants), relocations en lecture seule, aucun symbole laissé non résolu
LDFLAGS="-shared -Wl,-z,max-page-size=16384 -Wl,-z,relro -Wl,-z,now -Wl,--build-id=sha1 -Wl,--no-undefined"
rm -rf "$OUT"
for abi in ${ABIS//,/ }; do
  case "$abi" in
    arm64-v8a) tgt=aarch64-linux-android ;;
    x86_64) tgt=x86_64-linux-android ;;
    *) echo "architecture ignorée : $abi"; continue ;;
  esac
  real=/vendor/lib64/libOpenCL.so
  CC="$TC/clang --target=$tgt$API"
  tmp=$(mktemp -d)
  mkdir -p "$OUT/$abi"
  # bibliothèque de liaison (jamais embarquée) : son nom interne, le chemin du vrai pilote, devient la dépendance du calque
  $CC $CFLAGS -shared -Wl,-soname,$real -o "$tmp/libreal.so" "$SRC/stub.c"
  $CC $CFLAGS $LDFLAGS -Wl,-soname,libOpenCL.so -o "$OUT/$abi/libmtcl.so" "$SRC/mtcl_shim.c" -Wl,--no-as-needed "$tmp/libreal.so" -Wl,--as-needed -ldl -llog
  $CC $CFLAGS $LDFLAGS -Wl,-soname,libmtclprobe.so -DMTCL_REAL="\"$real\"" -o "$OUT/$abi/libmtclprobe.so" "$SRC/mtcl_probe.c" -ldl
  "$TC/llvm-strip" --strip-unneeded "$OUT/$abi/libmtcl.so" "$OUT/$abi/libmtclprobe.so"
  rm -rf "$tmp"
  # contrôles : nom interne et dépendance du calque, fonctions exportées
  d=$("$TC/llvm-readelf" -d "$OUT/$abi/libmtcl.so")
  echo "$d" | grep -E "SONAME|NEEDED"
  echo "$d" | grep -q "Library soname: \[libOpenCL.so\]" || { echo "::error::$abi : nom interne du calque"; exit 1; }
  echo "$d" | grep -q "Shared library: \[$real\]" || { echo "::error::$abi : dépendance du calque au pilote"; exit 1; }
  syms=$("$TC/llvm-nm" -D --defined-only "$OUT/$abi/libmtcl.so" | awk '{print $3}' | LC_ALL=C sort | tr '\n' ' ')
  echo "$abi calque : $syms"
  [ "$syms" = "clCreateCommandQueueWithProperties clCreateContext clCreateContextFromType mtcl_get_stats mtcl_init mtcl_set_low " ] || { echo "::error::$abi : fonctions du calque"; exit 1; }
  psyms=$("$TC/llvm-nm" -D --defined-only "$OUT/$abi/libmtclprobe.so" | awk '{print $3}' | LC_ALL=C sort | tr '\n' ' ')
  echo "$abi sonde : $psyms"
  case "$psyms" in *Java_app_manhwa_GpuPriorityKt_mtclInstall*Java_app_manhwa_GpuPriorityKt_mtclStats*) ;; *) echo "::error::$abi : fonctions de la sonde"; exit 1 ;; esac
  ls -la "$OUT/$abi"
done
