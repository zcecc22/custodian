# CLAUDE.md

## What this is
**Custodian Password Manager** (`xyz.frentzel.custodian`): a minimal, Selenized-dark password manager for KeePass
databases on Android, forked from [KeePassDX](https://github.com/Kunzisoft/KeePassDX) 4.6.3 (`e0500775e`). GPLv3.
The full name is for titles, About, the README and releases; the launcher and running text say "Custodian".
It is the phone-side sister of the user's Vault (`../../server/app-vault`): they exchange `.kdbx` files, nothing else.
Vault imports only KDBX 4 with AES, AES-KDF and a password alone.

The branch is `main`. Remotes: `github` (`git@github.com:zcecc22/custodian.git`, runs CI and releases) and `origin`
(the user's own git server). **Never push to upstream KeePassDX.** Upstream copyright headers stay in every
file. `NOTICE`, the README and About credit KeePassDX and KeePassDroid and say there is no affiliation. Keep
`NOTICE`'s change summary and third-party list matching the code.

## Commit policy
- Commit, push or tag only when the user asks. The initial fork was committed at their request (2026-12-29).
- Commits are signed with the user's hardware key, which needs a touch. Never bypass signing.
- Conventional messages: `feat(scope): ...`, `fix(...)`, `refactor(...)`, `chore(...)`.

## Build
- `ANDROID_HOME=/opt/android-sdk`, JDK 21, platform `android-37.2`, build-tools `37.0.0`. No NDK.
- One variant. The gate, run after every change set:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug && tools/check-invariants.sh
```

- No device or emulator on this machine: say what still needs a phone, and list it in `ISSUES.md`.
- `app/src/androidTest` and `database/src/androidTest` run in CI's `device` job on an emulator, against the debug build and,
  with `-Pcustodian.testRelease`, against the shrunk app. `SignInTest` signs in from another app (`LoginActivity`).
- Releases are shrunk by R8 but keep their names (`app/proguard-rules.pro`). What is found by name needs a rule there.
- `tools/reproduce.sh --twice` builds the committed state twice and compares. A date, path or random value in the
  APK breaks it.
- `just screenshots` renders every screen and dialog to `app/build/screenshots`. Look at them after a design change; the
  README uses copies in `docs/screenshots`.
- Lint has a baseline (`app/lint-baseline.xml`) with inherited findings. Never add to it: fix new findings. When
  old ones go, regenerate it with `./gradlew updateLintBaselineDebug`, and check that it only shrank.
- Dependency verification is on. Any dependency change regenerates `gradle/verification-metadata.xml` from an
  empty Gradle home (command in the README). Review the diff.
- Workflow actions are pinned to commit SHAs, with the tag in a comment.

## Releases
- A signed `vMAJOR.MINOR.PATCH` tag on `github` runs `release.yml`. The version comes only from the tag, never from
  a file. `0.x` is a prerelease. Two jobs: `build` has no secrets, `publish` signs. Keep it that way.
- The signing key is the user's (`tools/gen-signing-key.sh`). It must never change. Never read its password file
  or print secret values. See `docs/RELEASING.md`.

## Invariants
Those marked * are enforced by `tools/check-invariants.sh`.
- Less is more (the user's rule). Don't add a setting where a default will do, or bring back what was removed:
  Magikeyboard, tutorial, hardware keys, passphrases, strength meter, colours, image zoom, second icon set, settings
  import/export, themes, translations, KeePass 1 (`.kdb`) files, the recent files list, the template, tag, expiry and extra
  field editors, adding attachments, the settings that were cut. Ask first.
- One database: `PreferencesUtil.getDatabaseUri()`. `FileDatabaseHistoryAction.setDatabase()` changes it, only after an
  unlock or a creation, and drops what was kept about the old one. An unreachable file never loses its place.
  `OneDatabaseTest` covers it.
- One entry form (`EntryEditView`): title, username, password, one-time code, passkey row, key pair, URLs, notes. A passkey or
  key pair is read-only and can only be deleted; pairs are made in Vault (the user's decision, 2027-01-01). A private key is
  hidden until the user asks, also if the file doesn't protect it, and search skips the pair. `KPEX_*` names and values and
  `KEYPAIR_*` names are never shown (`EntryViewsTest`). Everything the form doesn't show
  stays in the `EntryInfo` as read, and is saved like that (`EditorFields.kt`).
- Libraries: the platform first, then AndroidX, Material and Bouncy Castle. Stable versions only*. Google and
  Maven Central only, no JitPack*. No native code*. Ask before adding one.
- No network permission*, also not through a library (`PermissionsTest`). No Android backup*.
- Colour values only in `res/values/colors.xml`*. Layouts and code use theme roles. `ContrastTest` holds text to 4.5:1.
- Android 12 is the minimum, so no branches for older versions.
- A save never goes over a version of the file that Custodian hasn't read: `SaveDatabaseRunnable` compares hashes and asks.
  It keeps the version before it (`PreviousVersion`), which goes with a new master password or another file. `SaveTest`
  covers it. `getBinaryDir()` is emptied at every open and close: keep nothing there.
- Autofill and the credential provider answer every request exactly once (`ProviderAnswerTest`).
- A lock is never lost: one that comes during a database task waits for the task to end (`LockTest`).
- Database tasks run one after the other, and look up their entries only when it is their turn. The service returns
  `START_NOT_STICKY` for them: Android must never repeat one after a crash, as creating a database empties the file.
- An action whose save fails or is cancelled is undone with `Database.undoPoint()`, never by hand. `FailedSaveTest` covers it.
- "Save a copy for Vault" (`withVaultSettings`) must stay readable by Vault, and leave the open database as it was.
  It leaves templates out. A merge never clears the recycle bin or templates group of the open database (`MergeTest`).
- A database must survive a save. `DatabaseRoundTripTest` covers each format, cipher and KDF, and a Vault export.
  Extend it before touching `database/` or `crypto/`. A file opened as KDBX 4 is saved as KDBX 4, as Vault needs that.
- Argon2 allocates on the Java heap: `getKdfLimits()` checks the memory first, so that a big setting is an error message
  and not a crash.

### Never rename: written inside `.kdbx` files
Other KeePass apps read these, and so do existing files.
- Passkeys: `KPEX_PASSKEY_*` (`model/PasskeyEntryFields.kt`).
- Key pairs: `KEYPAIR_TYPE`, `KEYPAIR_PUBLIC`, `KEYPAIR_PRIVATE` (`model/KeyPairEntryFields.kt`). Vault's `keypair.js` is the spec.
- One-time passwords: `otp` and the older field names in `otp/OtpEntryFields.kt`.
- Templates: `_etm_*` (`database/element/template/TemplateEngineCompatible.kt`).
- Further URLs: `URL_1`, `URL_2`…, written without a gap. `KP2A_URL*` is read too (`EditorFields.kt`, the same rules as
  Vault's `urls.js`). The interface shows each as a plain "URL".
- App origin: `AndroidApp*` (`model/AppOriginEntryField.kt`).
- The XML element names in `database/file/DatabaseKDBXXML.kt`, and custom data, which is kept as it was read.
- Entry colours aren't shown, but are kept on save.

Only `Generator` was changed, to "Custodian".

## Layout
- `crypto/`: AES and AES-KDF on the platform's `Cipher`; Argon2, ChaCha20, Twofish and signatures on Bouncy Castle.
- `database/`: the KDBX formats, entries, groups, templates, one-time passwords.
- `app/`: the interface (XML views, Material 3). `activities/legacy/` has the base activities, `credentialprovider/` autofill
  and passkeys, `services/` the notification services that hold the open database, `app/database/` the
  small SQLite file about the one database and its encrypted unlock data.
- `app/src/main/java/mozilla/`: Mozilla's public suffix code, unchanged. It keeps autofill from treating `a.co.uk`
  and `b.co.uk` as one site.

## Upstream fixes
The package names differ, so upstream commits don't apply as they are: read the commit and port it by hand.
Record the last one reviewed in `ISSUES.md`. Fixes to file formats, crypto, autofill and passkeys matter; the rest rarely.

## Design
Selenized Dark, as in Caret (`../caret`): background `#103c48`, cards and dialogs `#184956`, wells `#2d5b69`, text `#adbcbc`,
emphasis `#cad8d9`, and cyan `#41c7b9` as the one accent, also for Material's secondary role (blue is under 4.5:1 on
cards). Red is for errors, yellow for warnings, green for "safe". The logo is `ic_launcher_foreground.xml`; its paths are
repeated in the monochrome icon and `docs/logo.svg`.

The system draws the fingerprint and PIN sheet (`AuthenticationPrompt`) in the colours of the phone. An app can't change them.

Technical terms are capitalised in the interface, mid-sentence too, as in Caret (the user's rule): Database, Database File, Password, Username, Passkey, Key Pair, Keyfile, Master Key, Private and Public Key, One-time Code, Secret, Credential, Signature,
Authentication, Autofill, Device Unlock, User Verification, Clipboard, Recycle Bin, Blocklist, Web Domain, Encryption Algorithm, Key Derivation
Function, Transformation Rounds, Memory Usage, Parallelism, Sign In ("signs in" and "signing in" stay lowercase). Button labels
capitalise every main word ("Choose Another File"); titles, menu items and switches don't. Everyday words stay lowercase: entry,
group, file, app, browser, attachment, history, and a fingerprint of a finger.
