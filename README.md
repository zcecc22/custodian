<p align="center">
  <img src="docs/logo.svg" width="112" height="112" alt="Custodian logo: a cyan key with a round bow on dark teal">
</p>

<h1 align="center">Custodian Password Manager</h1>

<p align="center">
  <a href="https://github.com/zcecc22/custodian/actions/workflows/ci.yml"><img src="https://github.com/zcecc22/custodian/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status"></a>
  <a href="https://github.com/zcecc22/custodian/releases"><img src="https://img.shields.io/github/v/release/zcecc22/custodian?include_prereleases&sort=semver&label=release&labelColor=103c48&color=41c7b9" alt="Latest release"></a>
  <a href="LICENSE"><img src="https://img.shields.io/github/license/zcecc22/custodian?labelColor=103c48&color=4695f7" alt="Licence: GPLv3"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-75b938?labelColor=103c48" alt="Android 12 or later">
</p>

<p align="center"><b>A small password manager for KeePass databases on Android.</b></p>

Custodian keeps your passwords, passkeys and one-time codes in one encrypted `.kdbx` file that you own.
Other KeePass apps, such as KeePassXC, open the same file. The app has no network access at all.

It is a fork of [KeePassDX](https://github.com/Kunzisoft/KeePassDX) with fewer features, fewer libraries and
one dark theme. It isn't affiliated with KeePassDX ([credits](#credits)).

<p>
  <img src="docs/screenshots/files.png" width="200" alt="The first start: open a database or create one">
  <img src="docs/screenshots/editor.png" width="200" alt="The entry editor, with the passkey as one row">
  <img src="docs/screenshots/generator.png" width="200" alt="The password generator, with the strength in bits">
  <img src="docs/screenshots/settings.png" width="200" alt="The settings">
</p>

## What it does

- Works with one database, which it opens at every start.
- Opens and saves `.kdbx` 3.1 and 4 files (AES, ChaCha20, Twofish; AES-KDF, Argon2d, Argon2id), with a
  password, a key file or both. Old `.kdb` files must be converted first, for example with KeePassXC.
- Fills in logins in other apps and browsers, also from the suggestion strip of your keyboard.
- Creates passkeys and signs in with them, on Android 14 or later. An entry shows its passkey as one row.
- Shows the age key pairs that Vault stores, with their fingerprint, to copy either key.
- Shows one-time codes and takes a secret or an `otpauth://` link.
- Opens the database with your fingerprint, face or phone PIN, if you turn that on.
- Asks before it saves over a file that something else changed, and can merge the two. Keeps the version before the
  last save.
- Generates random passwords and shows their strength in bits.
- Has one short form for every entry, and groups. What other apps add (attachments, more fields, tags, icons,
  expiry dates, the history) stays in the file.

[docs/HELP.md](docs/HELP.md) explains how to set these up.

## Before you switch from KeePassDX

Two kinds of database don't open in Custodian:

- **Locked with a hardware key** (YubiKey challenge-response): remove the hardware key first, in KeePassDX or
  KeePassXC.
- **Argon2 with a lot of memory:** the limit is what Android gives an app, often 256 to 512 MiB. Custodian says
  so and doesn't open the file. Lower the memory in the app you use now.

Unlocking can also be slower than in KeePassDX, because Custodian has no C code. That has not been measured on
a phone yet.

Keep a copy of your database until you have opened and saved it here once. This is a young fork (0.x), and
it hasn't been audited.

## What differs from KeePassDX

| | |
|---|---|
| **Removed** | Magikeyboard, the tutorial, hardware keys, the passphrase generator, the strength rating, entry colours (kept in the file, not shown), image zoom, the second icon set, settings import and export, cosmetic settings, translations, donation prompts, KeePass 1 (`.kdb`) files, the list of recent files, editing templates, tags, extra fields and expiry dates, adding attachments, most settings |
| **Copying passwords** | always allowed; the clipboard is still cleared after a time |
| **Theme** | one: Selenized Dark |
| **Android** | 12 or later |
| **Cryptography** | the platform's AES, and Bouncy Castle for Argon2, ChaCha20 and Twofish, instead of bundled C code |
| **Libraries** | Joda-Time, Room, commons-io, androidx.biometric and others replaced by the platform; nothing from JitPack |
| **Passkeys** | no list of trusted browsers is built in: you approve each browser once |
| **Backup** | Android's cloud backup is off for the app |

## Install

Signed APKs will be on [GitHub Releases](https://github.com/zcecc22/custodian/releases). To get updates, point
[Obtainium](https://github.com/ImranR98/Obtainium) at `https://github.com/zcecc22/custodian` and turn on
"Include prereleases": 0.x versions are marked as such.

Some phones refuse apps from developers who haven't registered with Google, and Custodian isn't registered.
There, go through Android's steps for unverified apps in its developer settings, or run
`adb install custodian-X.Y.Z.apk` from a computer.

### Check what you install

- **The signature:** each release page lists the signing certificate's SHA-256, which never changes. Compare
  it with `apksigner verify --print-certs custodian-X.Y.Z.apk`.
- **Where it was built:** `gh attestation verify custodian-X.Y.Z.apk -R zcecc22/custodian` shows the commit and
  workflow, in a statement signed by GitHub.
- **That it is this source:** `tools/reproduce.sh X.Y.Z` builds the version again on your computer and compares
  it with the published APK, byte for byte except the signature.

## Using it with Vault

Custodian is the phone companion of Vault, my self-hosted web vault. The two share no connection: they
exchange `.kdbx` files. Custodian opens what Vault exports, and "Save a copy for Vault" in its menu writes the one
kind of file that Vault imports: `.kdbx` 4 with AES, AES-KDF and a password alone.

## Building

JDK 21 and an Android SDK with platform `android-37.2` and build-tools `37.0.0`.

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
tools/check-invariants.sh
```

The build checks every dependency against the SHA-256 in `gradle/verification-metadata.xml`. After changing
one, regenerate that file from an empty Gradle home, so nothing already cached is skipped:

```sh
GRADLE_USER_HOME=$(mktemp -d) ./gradlew --no-daemon --no-configuration-cache \
  --write-verification-metadata sha256 assembleDebug assembleRelease testDebugUnitTest lintDebug \
  :app:compileDebugAndroidTestKotlin :database:compileDebugAndroidTestKotlin
```

Releases are built and signed by GitHub Actions from a version tag: see
[docs/RELEASING.md](docs/RELEASING.md). To report a vulnerability, see [SECURITY.md](SECURITY.md).

## Credits

Nearly everything here is the work of others. Custodian is
[KeePassDX](https://github.com/Kunzisoft/KeePassDX) 4.6.3 by Jeremy Jamet (Kunzisoft) and its contributors, which
grew out of [KeePassDroid](https://github.com/bpellin/keepassdroid) by Brian Pellin. Thank you. The git history
keeps every one of their commits.

Custodian is not affiliated with or endorsed by either project. Please report its bugs
[here](https://github.com/zcecc22/custodian/issues), not to them. If you want the full app, or want to support
the people who wrote it, use [KeePassDX](https://www.keepassdx.com).

It also builds on [Bouncy Castle](https://www.bouncycastle.org/), Mozilla's public suffix code, the
[Selenized](https://github.com/jan-warchol/selenized) palette by Jan Warchoł, and the icons and libraries in
[NOTICE](NOTICE).

Custodian is free software under the GPLv3, and is developed with the help of an AI coding assistant.
