# Security policy

## Reporting a vulnerability

Please report it privately, not in a public issue: on GitHub, open
[Report a vulnerability](https://github.com/zcecc22/custodian/security/advisories/new). Say which version you use,
what an attacker needs and what they get. A way to reproduce it helps most. Never send a real database or
password.

Custodian is maintained by one person, so there is no guaranteed response time. You will be credited in the
advisory unless you'd rather not be. There is no bounty.

Most of the code comes from [KeePassDX](https://github.com/Kunzisoft/KeePassDX). If the flaw is there too, please
report it to [that project](https://github.com/Kunzisoft/KeePassDX/security/advisories/new) as well.

## Which versions get fixes

Only the latest release. A fix is published as a new version, not backported.

## What counts

Custodian should protect a locked database, on the phone and wherever the file goes, as well as its password
and key derivation allow. While it is unlocked, other apps should get nothing you didn't select. It can't
protect against a phone that is rooted or taken over, or against a weak master password.
