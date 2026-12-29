package com.kunzisoft.keepass.credentialprovider

enum class TypeMode(val useUserVerification: Boolean = false) {
    DEFAULT,
    AUTOFILL,
    PASSWORD(useUserVerification = true),
    PASSKEY(useUserVerification = true)
}