# Using Custodian

## Files and sync

A database is one `.kdbx` file. Custodian opens it through Android's file picker, so it can be on the phone or
in any app that offers its files there, such as a Nextcloud or Syncthing folder. Custodian has no network
access and doesn't sync by itself.

If the file changed elsewhere while it was open here, Custodian tells you and lets you reload or merge.
Keep backups: a lost file can't be recovered.

If the file picker doesn't open, the phone has no file manager that supports it. Install one that does.

## Credentials

The master password, a key file, or both protect the database. Nobody can reset them.

- Choose a long password you use nowhere else.
- A key file is a second thing an attacker needs. Its content must never change, and you need a copy
  apart from the database. Any file works, but one with random content is best.
- Hardware keys are not supported.

## Device unlocking

Turn on biometric or screen-lock unlocking in Settings → Device unlocking. On the unlock screen, type the
password once and tap the fingerprint button. Custodian then keeps the password encrypted with a key in
the phone's Keystore, which opens only for you. With "Temp device unlocking" the encrypted password is
not written to storage, and expires.

You still need the master password: Android deletes the key when the enrolled fingerprints change.

## Passkeys

Passkeys need Android 14 or later. In Android's settings, search for "Passwords, passkeys & accounts" and choose
Custodian as the service. Passkeys are saved in your database, in the same fields as KeePassXC uses.

The first time a browser uses a passkey, Custodian asks whether to trust it, because a browser says for
itself which website you are on. Accept only a browser you installed yourself. The list is in Settings →
Form filling → Passkeys settings → Privileged apps.

## User verification

Some websites ask for proof that it is you before a passkey is used. Custodian then asks for your fingerprint
or screen lock. If those aren't available, it asks for the first characters of the database password.

## Autofill

In Settings → Form filling, choose Custodian as Android's autofill service. Tap a login field to see matching
entries. An entry matches by its URL, or by the app you filled it in for.

Browsers may need their own setting. In Chrome: Settings → Autofill services → Autofill using another service.

If your keyboard shows suggestions, "Inline suggestions" puts the entries there.

## Clipboard

Copied passwords are deleted from the clipboard after a time you set in Settings → Form filling. Some
keyboards keep a history of their own, which Custodian can't clear. Autofill avoids the clipboard.

## One-time passwords

Edit an entry and add a one-time password with the secret from the website, or open an `otpauth://` link,
for example from a QR code scanner, and choose Custodian. Keeping the codes beside the passwords is
convenient, but whoever opens the database has both.
