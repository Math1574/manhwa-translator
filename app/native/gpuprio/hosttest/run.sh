#!/usr/bin/env bash
# Essai du calque sur l'ordinateur (glibc) : mêmes règles de nom interne et de recherche des fonctions que sur Android pour ce qui compte ici.
set -euo pipefail
D=$(cd "$(dirname "$0")" && pwd); S="$D/.."; T=$(mktemp -d)
CC=${CC:-cc}; F="-std=c11 -Wall -Wextra -Werror -O2 -fPIC"
mkdir -p "$T/vendor" "$T/inc/android"
printf '#define ANDROID_LOG_INFO 4\n#define ANDROID_LOG_WARN 5\nint __android_log_print(int, const char*, const char*, ...);\n' > "$T/inc/android/log.h"
printf '#include <stdio.h>\n#include <stdarg.h>\nint __android_log_print(int p, const char* t, const char* f, ...) { (void)p; va_list a; va_start(a, f); printf("[%%s] ", t); vprintf(f, a); printf("\\n"); va_end(a); return 0; }\n' > "$T/log.c"
REAL="$T/vendor/libOpenCL.so"
$CC $F -shared -Wl,-soname,libOpenCL.so -o "$REAL" "$D/fake_opencl.c"
$CC $F -shared -Wl,-soname,"$REAL" -o "$T/libreal.so" "$S/stub.c"
$CC $F -shared -o "$T/liblogfake.so" "$T/log.c"
$CC $F -fvisibility=hidden -I"$T/inc" -shared -Wl,-soname,libOpenCL.so -o "$T/libmtcl.so" "$S/mtcl_shim.c" -Wl,--no-as-needed "$T/libreal.so" -Wl,--as-needed "$T/liblogfake.so" -ldl
readelf -d "$T/libmtcl.so" | grep -E "NEEDED|SONAME"
$CC $F -shared -o "$T/libaccel.so" "$D/fake_accel.c" -ldl
$CC -std=c11 -Wall -Wextra -Werror -O2 -DMTCL_NO_JNI -DMTCL_REAL="\"$REAL\"" -o "$T/driver" "$D/driver.c" "$S/mtcl_probe.c" -ldl
# le vrai pilote se trouve par son nom (comme sur le téléphone, par le lien vers les bibliothèques du fabricant)
export REAL ACCEL="$T/libaccel.so" LD_LIBRARY_PATH="$T:$T/vendor"
fail=0
check() { local want="$1"; shift; local out; out=$("$@" 2>&1); echo "$out" | sed 's/^/  /'; echo "$out" | grep -q -- "$want" && echo "ok : $want" || { echo "ÉCHEC : attendu « $want »"; fail=1; }; }
echo "— priorité basse"; check "accel=0 installé=1 priorité=0x40cc file=4 appels=1 mesures=\[1 1 0 0 16587 1 1 0\]" "$T/driver" "$T/libmtcl.so" low
echo "— mode normal (mesures comparées)"; check "accel=0 installé=1 priorité=0x40cb file=2 appels=1" "$T/driver" "$T/libmtcl.so" normal
echo "— pilote qui refuse la priorité basse : contexte recréé comme demandé"; FAKE_REFUSE_LOW=1 check "accel=0 installé=1 priorité=0x40cb file=4 appels=2 mesures=\[1 0 1 0 16587" "$T/driver" "$T/libmtcl.so" low
echo "— pilote déjà chargé sous son nom : calque retiré, rien ne change"; check "accel=0 installé=0 priorité=0x40cb" "$T/driver" "$T/libmtcl.so" preloaded
echo "— calque introuvable : rien ne change"; check "accel=0 installé=0 priorité=0x40cb" "$T/driver" "$T/absent.so" low
rm -rf "$T"
[ $fail = 0 ] && echo "calque : tout est bon" || { echo "calque : échec"; exit 1; }
