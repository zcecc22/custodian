#!/usr/bin/env bash
set -euo pipefail

# Breaks each invariant in a small copy and expects check-invariants.sh to notice.

script=$(cd "$(dirname "$0")" && pwd)/check-invariants.sh
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

fresh() {
    rm -rf "$work/repo"
    mkdir -p "$work/repo"/{app,database,crypto}/src/main/java "$work/repo/app/src/main/res/values" "$work/repo/gradle"
    cd "$work/repo"
    touch {app,database,crypto}/build.gradle.kts
    echo '<application android:allowBackup="false"/>' > app/src/main/AndroidManifest.xml
    printf 'repositories {\n    google()\n    mavenCentral()\n}\n' > settings.gradle.kts
    echo 'material = "1.9.0"' > gradle/libs.versions.toml
    echo '<color name="a">#103c48</color>' > app/src/main/res/values/colors.xml
}

# expect WANT DESCRIPTION [FILE LINE]: appends LINE to FILE in a fresh copy, then runs the check.
expect() {
    fresh
    if [[ -n "${3:-}" ]]; then echo "$4" >> "$3"; fi
    local got=0
    "$script" > /dev/null 2>&1 || got=1
    [[ "$got" == "$1" ]] || { echo "FAIL: $2 (want $1, got $got)" >&2; exit 1; }
    echo "ok: $2"
}

expect 0 "clean tree"
expect 1 "network permission" app/src/main/AndroidManifest.xml '<uses-permission android:name="android.permission.INTERNET"/>'
expect 1 "another repository" settings.gradle.kts '    maven("https://jitpack.io")'
expect 1 "beta library" gradle/libs.versions.toml 'viewpager2 = "1.1.0-beta02"'
expect 1 "native source" crypto/src/main/aes.c 'int main;'
expect 1 "native library loaded" crypto/src/main/java/A.kt 'System.loadLibrary("argon2")'
expect 1 "colour literal in a resource" app/src/main/res/values/styles.xml '<item name="c">#ffffff</item>'
expect 1 "colour literal in code" app/src/main/java/A.kt 'setTextColor(Color.RED)'
expect 1 "old package name" app/src/main/java/A.kt 'import com.kunzisoft.keepass.R'
fresh; sed -i 's/"false"/"true"/' app/src/main/AndroidManifest.xml
if "$script" > /dev/null 2>&1; then echo "FAIL: backup allowed" >&2; exit 1; fi
echo "ok: backup allowed"
