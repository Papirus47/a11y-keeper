#!/bin/bash
# Собирает подписанный APK без Gradle: aapt2 -> javac -> d8 -> zip -> apksigner.
#
#   scripts/build-apk.sh <каталог-проекта>
#
# Нужен Android SDK (переменная ANDROID_HOME или ANDROID_SDK_ROOT):
#   платформа android-36 (android.jar), build-tools (aapt2, d8, apksigner)
# и JDK 17+.
#
# Подпись (необязательно, без неё APK соберётся неподписанным):
#   KEYSTORE      путь к .jks
#   KS_PASSWORD   пароль хранилища и ключа
#   KS_ALIAS      псевдоним ключа (по умолчанию apps)
#
# Результат: <проект>/build/app.apk (или build/app-unsigned.apk)
set -euo pipefail

P=$(cd "${1:?usage: build-apk.sh <project-dir>}" && pwd)
OUT=$P/build

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[ -n "$SDK" ] || { echo "Не задан ANDROID_HOME / ANDROID_SDK_ROOT" >&2; exit 1; }

BT=$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)
BT=${BT%/}
find_tool() {  # берём из build-tools, иначе из PATH
  if [ -n "$BT" ] && [ -x "$BT/$1" ]; then echo "$BT/$1"; else command -v "$1"; fi
}
AAPT2=$(find_tool aapt2) || true
D8=$(find_tool d8) || true
APKSIGNER=$(find_tool apksigner) || true
[ -n "$AAPT2" ] && [ -x "$AAPT2" ] || { echo "Не найден aapt2 (нужен Android build-tools)" >&2; exit 1; }
[ -n "$D8" ] && [ -x "$D8" ] || { echo "Не найден d8 (нужен Android build-tools)" >&2; exit 1; }
[ -n "$APKSIGNER" ] && [ -x "$APKSIGNER" ] || { echo "Не найден apksigner (нужен Android build-tools)" >&2; exit 1; }

ANDROID_JAR=$(ls "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)
[ -n "$ANDROID_JAR" ] || ANDROID_JAR=$(ls "$SDK"/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)
[ -n "$ANDROID_JAR" ] || { echo "Нет android.jar (platforms/android-*/android.jar) в $SDK" >&2; exit 1; }

prop() { [ -f "$P/app.properties" ] && sed -n "s/^$1=//p" "$P/app.properties" | head -1 || true; }
VCODE=$(prop versionCode); VCODE=${VCODE:-1}
VNAME=$(prop versionName); VNAME=${VNAME:-1.0}
MINSDK=$(prop minSdk); MINSDK=${MINSDK:-26}
TARGETSDK=$(prop targetSdk); TARGETSDK=${TARGETSDK:-36}

[ -f "$P/AndroidManifest.xml" ] || { echo "Нет AndroidManifest.xml в $P" >&2; exit 1; }

rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "1/5 Ресурсы"
RES=()
if [ -d "$P/res" ] && [ -n "$(ls -A "$P/res")" ]; then
  "$AAPT2" compile --dir "$P/res" -o "$OUT/res.zip"
  RES=("$OUT/res.zip")
fi
ASSETS=()
[ -d "$P/assets" ] && ASSETS=(-A "$P/assets")
"$AAPT2" link -I "$ANDROID_JAR" --manifest "$P/AndroidManifest.xml" \
  --min-sdk-version "$MINSDK" --target-sdk-version "$TARGETSDK" \
  --version-code "$VCODE" --version-name "$VNAME" \
  "${ASSETS[@]}" --java "$OUT/gen" -o "$OUT/base.apk" "${RES[@]}"

echo "2/5 Java"
javac --release 8 -classpath "$ANDROID_JAR" -Xlint:-options -encoding UTF-8 -nowarn \
  -d "$OUT/classes" $(find "$P/java" "$OUT/gen" -name '*.java')

echo "3/5 Dex"
"$D8" --release --min-api "$MINSDK" --lib "$ANDROID_JAR" --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')

echo "4/5 Упаковка"
python3 - "$OUT/base.apk" "$OUT/dex/classes.dex" "$OUT/aligned.apk" <<'EOF'
import sys, zipfile
src, dex, dst = sys.argv[1:]
with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, "w") as zout:
    entries = [(i, zin.read(i.filename)) for i in zin.infolist()]
    entries.append((zipfile.ZipInfo("classes.dex"), open(dex, "rb").read()))
    entries[-1][0].compress_type = zipfile.ZIP_DEFLATED
    for info, data in entries:
        out = zipfile.ZipInfo(info.filename, date_time=info.date_time)
        out.compress_type = info.compress_type
        out.external_attr = info.external_attr
        if out.compress_type == zipfile.ZIP_STORED:  # resources.arsc выравниваем по 4 байта
            start = zout.fp.tell() + 30 + len(out.filename.encode())
            out.extra = b"\0" * ((-start) % 4)
        zout.writestr(out, data)
EOF

echo "5/5 Подпись"
if [ -n "${KEYSTORE:-}" ] && [ -n "${KS_PASSWORD:-}" ]; then
  KS_ALIAS=${KS_ALIAS:-apps}
  "$APKSIGNER" sign --ks "$KEYSTORE" --ks-key-alias "$KS_ALIAS" \
    --ks-pass "pass:$KS_PASSWORD" --key-pass "pass:$KS_PASSWORD" \
    --out "$OUT/app.apk" "$OUT/aligned.apk"
  "$APKSIGNER" verify "$OUT/app.apk"
  echo "Готово: $OUT/app.apk ($VNAME, versionCode $VCODE)"
else
  cp "$OUT/aligned.apk" "$OUT/app-unsigned.apk"
  echo "Готово без подписи: $OUT/app-unsigned.apk ($VNAME, versionCode $VCODE)"
fi
