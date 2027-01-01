# Using Custodian

## The database

Custodian works with one database, a `.kdbx` file. At the first start you open an existing file or create one, and
from then on Custodian goes straight to it. The file stays where you keep it: on the phone, or in any app that
offers its files to Android's file picker, such as Nextcloud. Custodian has no network access and doesn't sync by
itself.

- **To use another file:** Settings → Database File. The old one stays until the new one is unlocked, and its file
  is never deleted.
- **If the file can't be reached,** for example because its cloud app is offline, the unlock screen says so. Try
  again later, or choose another file if you moved it.
- **If the file changed elsewhere** while it was open here, Custodian doesn't save over it. It asks whether to merge
  both versions, overwrite the other one, or cancel.
- **To go back to the version before the last save:** Settings → Previous version saves a copy of it. Custodian keeps
  one, still encrypted, and deletes it when you change the master password or the database file.

Keep backups: a lost file can't be recovered. If the file picker doesn't open, the phone has no file manager
that supports it. Install one that does.

## Credentials

The master password, a key file, or both protect the database. Nobody can reset them.

- Choose a long password you use nowhere else.
- A key file is a second thing an attacker needs. Its content must never change, and you need a copy
  apart from the database. Any file works, but one with random content is best.
- Hardware keys are not supported.

## Device Unlock

Turn on Settings → Device Unlock. On the unlock screen, type the password once and confirm with your fingerprint,
your face or the phone's PIN. Custodian then keeps the password encrypted with a key in the phone's Keystore.

Whoever knows the PIN of the phone can then open the database. You still need the master password: Android
deletes the key when the phone's screen lock is removed.

## Passkeys

Passkeys need Android 14 or later. In Android's settings, search for "Passwords, passkeys & accounts" and choose
Custodian as the service. Passkeys are saved in your database, in the same fields as KeePassXC uses.

The first time a browser uses a passkey, Custodian asks whether to trust it, because a browser says for
itself which website you are on. Accept only a browser you installed yourself. The list is in Settings →
Trusted browsers.

An entry shows its passkey as one row with the website and the username. When you edit the entry you can delete the
passkey, but not change it: a new one always comes from the website or app.

## Exchange with Vault

In an open database, choose "Save a copy for Vault" from the menu. The copy always has the format that Vault can
import, and your own file keeps its settings. The copy is protected by the master password alone, also if your
database needs a key file.

## Key pairs

Vault can store an age key pair in an entry. Custodian shows its type, fingerprint and public key, and the private key
once you tap to show it. A long public key is cut short on the screen, but copying takes all of it. When you edit the
entry you can delete the pair, but not change it: new ones are made in Vault. Files encrypted to a deleted key can't be
decrypted without another copy of it.

## User verification

Some websites ask for proof that it is you before a passkey is used. Custodian then asks for your fingerprint
or screen lock. If those aren't available, it asks for the first characters of the database password.

## Autofill

In Settings, turn on "Fill in with Custodian" and choose it in Android's list. Tap a login field to see matching
entries, also in the suggestions of your keyboard. An entry matches by any of its URLs, or by the app you filled it in for.

An app on the blocklist is that app only. A website on it includes the ones below it: `bank.com` also blocks
`www.bank.com`, but not `mybank.com`.

Browsers may need their own setting. In Chrome: Settings → Autofill services → Autofill using another service.

## Clipboard

Copied passwords are deleted from the clipboard after a time you set in Settings → Clipboard timeout. Some
keyboards keep a history of their own, which Custodian can't clear. Autofill avoids the clipboard.

## One-time passwords

Edit an entry and paste the secret or the `otpauth://` link from the website, or open such a link, for example
from a QR code scanner, and choose Custodian. Keeping the codes beside the passwords is
convenient, but whoever opens the database has both.

## Fields from other apps

Custodian's entries have a title, username, password, URLs, one-time code, passkey, key pair and notes. What another KeePass app
added, such as more fields, attachments, an expiry date, tags or an own icon, stays in the file. You can look at the
extra fields, and open, save or delete attachments, but not add any.
