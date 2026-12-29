package xyz.frentzel.custodian.model

import android.os.Parcelable
import xyz.frentzel.custodian.database.element.Field
import kotlinx.parcelize.Parcelize

/**
 * Wrapped class for field to manage the current protection state in views
 */
@Parcelize
data class FieldProtection(
    val field: Field,
    var isRevealed: Boolean,
    var needUserVerificationToReveal: Boolean = true
): Parcelable