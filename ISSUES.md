# Issues

What is open, most important first. Remove an item when it is done; git keeps the history.

## Check on a phone

None of this can be checked by the JVM tests. CI's emulator covers one unlock and lock.

1. **Unlock time with a real database.** Argon2 now runs in Java. 1 to 3 s is a guess; only a computer was
   measured (0.3 s for 64 MiB and 10 passes). If it is too slow, lower the passes or use AES-KDF.
2. **Autofill** in Chrome, Firefox and an app, with and without inline suggestions, and saving a new login.
3. **Passkeys** (Android 14+): create one and sign in, with the question about the browser. Then open the file in
   KeePassXC.
4. **Biometric and screen-lock unlock**: link, unlock, cancel, rotate while the prompt shows, add a fingerprint.
5. **Links and sharing**: an `otpauth://` link, and a URL shared to Custodian.
6. **Rewritten controls**: tags in the entry editor, the tabs of the icon picker, image attachments.
7. **Every screen in the new theme**, above all entry, entry editor, groups, dialogs and notifications.
8. **Exchange with Vault**: open its export, and import a file saved here with AES-KDF.

## Before the first release (user)

1. Run `tools/gen-signing-key.sh`, back the folder up, and add the secrets and the variable (`docs/RELEASING.md`).
2. Sign and push `v0.1.0`.
3. On git.frentzel.xyz, change the default branch from `master` to `main`.

## Backlog

1. **Update AndroidX and Material.** Versions are the ones upstream used in 4.6.3 (Material 1.9, Core 1.10). No
   known vulnerabilities (OSV, 2026-12-29), but they are old.
2. **Shrink the app with R8.** The build is unshrunk, as upstream's was. Needs keep rules, and the device tests against the
   shrunk build.
3. **Clear the lint baseline** (154 inherited findings), then remove the file.
4. **Refresh the public suffix list** (`app/src/main/assets/publicsuffixes`) and write down how it is made.
5. **Follow upstream.** Last commit reviewed: `e0500775e` (4.6.3).
6. **Direct link with Vault.** This would end "no network access", so it needs its own design and threat model first.
7. **Candidates to cut next**, for the user to decide: `.kdb` support, the settings down to about 15, HOTP, one of
   the two device unlock modes.
