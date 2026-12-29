package xyz.frentzel.custodian.credentialprovider

enum class TypeMode(val useUserVerification: Boolean = false) {
    DEFAULT,
    AUTOFILL,
    PASSWORD(useUserVerification = true),
    PASSKEY(useUserVerification = true)
}