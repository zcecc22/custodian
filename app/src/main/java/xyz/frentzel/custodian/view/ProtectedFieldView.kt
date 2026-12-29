package xyz.frentzel.custodian.view

interface ProtectedFieldView {

    var onRevealChanged: ((isRevealed: Boolean) -> Unit)?

    fun setProtection(
        isProtected: Boolean,
        isRevealedByDefault: Boolean,
        needUserVerificationToReveal: Boolean
    )

    fun isRevealed(): Boolean
    fun mask()
    fun reveal()
}