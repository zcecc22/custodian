#!/usr/bin/env bash
set -euo pipefail

# Usage: check-invariants.sh
#
# Every check scans the working tree, so it takes no arguments: run it from the repository root
# (the gate, CI, the release workflow and the pre-commit hook all do).

fail() { echo "$1" >&2; exit 1; }
sources=(app/src/main database/src/main crypto/src/main)

# The app has no network access. PermissionsTest checks the same with the libraries' manifests merged in.
if grep -rn 'android\.permission\.\(INTERNET\|ACCESS_NETWORK_STATE\)' "${sources[@]}" --include=AndroidManifest.xml; then
    fail "network permission above: Custodian works without one"
fi

# The Android backup would copy settings and the encrypted unlock data off the phone.
grep -q 'android:allowBackup="false"' app/src/main/AndroidManifest.xml || fail "AndroidManifest.xml: allowBackup must be false"

# Libraries come from Google and Maven Central, in stable versions.
if grep -nE 'maven *(\(|\{)|jitpack|mavenLocal' settings.gradle.kts; then
    fail "settings.gradle.kts: only google() and mavenCentral()"
fi
if grep -niE '^[a-z0-9-]+ *= *".*(alpha|beta|rc|snapshot)' gradle/libs.versions.toml; then
    fail "pre-release version above: stable dependencies only"
fi

# No native code: Java crypto only, so there is no C to audit and no NDK to build with.
if find "${sources[@]}" -name '*.c' -o -name '*.cpp' -o -name '*.h' -o -name '*.so' | grep .; then
    fail "native code above"
fi
if grep -rnE 'System\.loadLibrary|externalNativeBuild' "${sources[@]}" ./*/build.gradle.kts; then
    fail "native code loaded above"
fi

# Colours come from res/values/colors.xml: a literal anywhere else drifts from the palette.
if grep -rnE '"#[0-9A-Fa-f]{3,8}"|>#[0-9A-Fa-f]{3,8}<|@android:color/(white|black)' app/src/main/res --include=*.xml \
    | grep -v '^app/src/main/res/values/colors\.xml:'; then
    fail "colour literal above: take it from res/values/colors.xml"
fi
if grep -rnE '\bColor\.(RED|GREEN|BLUE|YELLOW|CYAN|MAGENTA|parseColor)\b|0x[Ff]{2}[0-9A-Fa-f]{6}\.toInt' app/src/main/java; then
    fail "colour literal above: take it from the theme or R.color"
fi

# The rename is complete. Copyright notices name Kunzisoft without the package.
if grep -rn 'com\.kunzisoft' ./*/src ./*/build.gradle.kts; then
    fail "old package name above: use xyz.frentzel.custodian"
fi
