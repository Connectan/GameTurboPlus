#!/bin/bash
# ゲームターボ＋ をビルドして dist/ に出す。
# release.jks は上書き更新に必要なので消さないこと。
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"; BT="$SDK/build-tools/35.0.0"; JAR="$SDK/platforms/android-35/android.jar"
W="$(mktemp -d)"; trap 'rm -rf "$W"' EXIT; mkdir -p dist
[ -f release.jks ] || keytool -genkeypair -keystore release.jks -storepass turboplus -alias turboplus -keyalg RSA -keysize 2048 -validity 10000 -dname CN=TurboPlus 2>/dev/null
build() { # モジュール 出力名
  local m="$1" o="$W/$1"; mkdir -p "$o"/{gen,classes,dex}; local res=()
  if [ -d "$m/res" ]; then "$BT/aapt2" compile --dir "$m/res" -o "$o/res.zip"; res=("$o/res.zip"); fi
  "$BT/aapt2" link -I "$JAR" --manifest "$m/AndroidManifest.xml" --java "$o/gen" -o "$o/base.apk" ${res[@]+"${res[@]}"}
  javac -encoding UTF-8 -nowarn -Xlint:-options -source 11 -target 11 -classpath "$JAR" -d "$o/classes" $(find "$m/src" "$o/gen" -name '*.java')
  find "$o/classes" -name '*.class' -print0 | xargs -0 "$BT/d8" --min-api 30 --lib "$JAR" --output "$o/dex"
  (cd "$o/dex" && zip -q ../base.apk classes.dex)
  "$BT/zipalign" -f 4 "$o/base.apk" "$o/aligned.apk"
  "$BT/apksigner" sign --v4-signing-enabled false --ks release.jks --ks-pass pass:turboplus --out "dist/$2" "$o/aligned.apk"
  echo "dist/$2"
}
build app GameTurboPlus-3.14.apk
