# Issues

What is open, most important first. Remove an item when it is done; git keeps the history.

## Check on a phone

The emulator covers unlocking, signing in to a test app with a password and a passkey, creating one, and autofill.
It has no browser, fingerprint, cloud app or real speed.

1. **Unlock time with a real database.** Argon2 now runs in Java. 1 to 3 s is a guess; only a computer was
   measured (0.3 s for 64 MiB and 10 passes). If it is too slow, lower the passes or use AES-KDF.
2. **Autofill** in Chrome, Firefox and an app, with and without inline suggestions. It must go straight to the
   unlock screen of the one database.
3. **Passkeys** (Android 14+): create one and sign in, with the question about the browser. Sign in again after editing
   that entry, delete a passkey, then open the file in KeePassXC.
4. **Device unlock**: one switch now, with a new key, so link the phone again. Unlock with a fingerprint and with
   the PIN, cancel, rotate while the prompt shows. After a cold launch, the sheet that opens by itself must look the
   same as the one from the Unlock button (it was grey, with uneven borders).
5. **One database**: restart, change the file and cancel, change it for real, and start with the file in a cloud app
   that is offline.
6. **Links and sharing**: an `otpauth://` link, and a URL shared to Custodian.
7. **Rewritten controls**: the entry form (also rotated, and adding and removing a URL), the settings, the tabs of the icon picker for groups, image
   attachments.
8. **Every screen in the new theme**, above all entry, entry editor, groups, dialogs and notifications.
9. **Exchange with Vault**: a login with a passkey, there and back, with "Save a copy for Vault". Then sign in with it.
10. **A file in a cloud app**: change it on a computer while it is open here, then save. Custodian must ask. Some cloud apps
    may show an old copy for a while, or change the file themselves, which would make it ask too often.
11. **Clipboard**: copy a password, switch to another app and wait 20 s. Pasting must give nothing.
12. **Swipe the app away** right after a save: the database must be locked.
13. **Key pairs**: an entry with one from Vault. Show and copy the private key, with the fingerprint prompt. Copy a
    post-quantum public key and check that all 1959 characters arrive. Then "Save a copy for Vault" and import it there.

## For the user

1. On git.frentzel.xyz, change the default branch from `master` to `main`.

## Backlog

1. **Clear the lint baseline** (125 inherited findings), then remove the file.
2. **Refresh the public suffix list** (`app/src/main/assets/publicsuffixes`) and write down how it is made.
3. **Follow upstream.** Last commit reviewed: `e0500775e` (4.6.3).
4. **Direct link with Vault.** This would end "no network access", so it needs its own design and threat model first.
