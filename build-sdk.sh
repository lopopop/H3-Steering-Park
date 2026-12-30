#!/usr/bin/env bash
# Standalone build using Android SDK 34 and JDK 17. The output is unsigned.
set -euo pipefail
cd "$(dirname "$0")"
B=${BUILD_TOOLS:-${ANDROID_HOME:-}/build-tools/34.0.0}
A=${ANDROID_JAR:-${ANDROID_HOME:-}/platforms/android-34/android.jar}
M=app/src/main
O=$(mktemp -d)
trap 'rm -rf "$O"' EXIT
mkdir -p "$O/classes" out
bash tests/run.sh
compiler=(javac -source 8 -target 8)
if [[ -n ${ECJ_JAR:-} ]]; then compiler=(java -jar "$ECJ_JAR" -1.8 -proc:none); fi
"${compiler[@]}" -encoding UTF-8 -classpath "$A" -d "$O/classes" "$M"/java/dev/h3/steering/*.java
"$B/d8" --min-api 21 --lib "$A" --output "$O" "$O"/classes/dev/h3/steering/*.class
sed 's/<manifest /<manifest package="dev.h3.steering.park.beta" /' "$M/AndroidManifest.xml" > "$O/AndroidManifest.xml"
"$B/aapt2" compile --dir "$M/res" -o "$O/res.zip"
"$B/aapt2" link -I "$A" --manifest "$O/AndroidManifest.xml" --min-sdk-version 21 --target-sdk-version 25 --version-code 23 --version-name 1.9.0-beta.1 -o "$O/base.apk" "$O/res.zip"
(cd "$O"; zip -q base.apk classes.dex)
"$B/zipalign" -f 4 "$O/base.apk" out/H3-Steering-Park-unsigned.apk
