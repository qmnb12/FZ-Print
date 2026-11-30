#!/bin/sh
set -e
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SRC="$ROOT/app/src/main/cpp/xqx"
OUT="$ROOT/app/src/main/jniLibs/arm64-v8a/libxqx.so"
mkdir -p "$(dirname "$OUT")"
"${CLANG:-clang}" -O2 -std=c11 -D_GNU_SOURCE -I"$SRC" -o "$OUT" "$SRC/foo2xqx.c" "$SRC/jbig.c" "$SRC/jbig_ar.c" -lm
