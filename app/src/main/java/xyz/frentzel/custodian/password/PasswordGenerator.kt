/*
 * Copyright 2019 Jeremy Jamet / Kunzisoft.
 *
 * This file is part of KeePassDX.
 *
 *  KeePassDX is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  KeePassDX is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with KeePassDX.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
package xyz.frentzel.custodian.password

import android.content.res.Resources
import xyz.frentzel.custodian.R
import java.math.BigInteger
import java.security.SecureRandom
import java.util.Random

class PasswordGenerator(private val resources: Resources) {

    @Throws(IllegalArgumentException::class)
    fun generatePassword(
        length: Int,
        upperCase: Boolean,
        lowerCase: Boolean,
        digits: Boolean,
        minus: Boolean,
        underline: Boolean,
        space: Boolean,
        specials: Boolean,
        brackets: Boolean,
        extended: Boolean,
        considerChars: String,
        ignoreChars: String,
        atLeastOneFromEach: Boolean,
        excludeAmbiguousChar: Boolean
    ): GeneratedPassword {
        // Desired password length is 0 or less
        if (length <= 0) {
            throw IllegalArgumentException(resources.getString(R.string.error_wrong_length))
        }

        // No option has been checked
        if (!upperCase
            && !lowerCase
            && !digits
            && !minus
            && !underline
            && !space
            && !specials
            && !brackets
            && !extended
            && considerChars.isEmpty()) {
            throw IllegalArgumentException(resources.getString(R.string.error_pass_gen_type))
        }

        // Filter builder
        val passwordFilters = PasswordFilters().apply {
            this.length = length
            this.ignoreChars = ignoreChars
            if (excludeAmbiguousChar)
                this.ignoreChars += AMBIGUOUS_CHARS
            if (upperCase) {
                addFilter(UPPERCASE_CHARS, atLeastOneFromEach)
            }
            if (lowerCase) {
                addFilter(LOWERCASE_CHARS, atLeastOneFromEach)
            }
            if (digits) {
                addFilter(DIGIT_CHARS, atLeastOneFromEach)
            }
            if (minus) {
                addFilter(MINUS_CHAR, atLeastOneFromEach)
            }
            if (underline) {
                addFilter(UNDERLINE_CHAR, atLeastOneFromEach)
            }
            if (space) {
                addFilter(SPACE_CHAR, atLeastOneFromEach)
            }
            if (specials) {
                addFilter(SPECIAL_CHARS, atLeastOneFromEach)
            }
            if (brackets) {
                addFilter(BRACKET_CHARS, atLeastOneFromEach)
            }
            if (extended) {
                addFilter(extendedChars(), atLeastOneFromEach)
            }
            if (considerChars.isNotEmpty()) {
                addFilter(considerChars, atLeastOneFromEach)
            }
        }

        // Read before the generation, which consumes the minimums
        val strengthInBits = passwordFilters.strengthInBits()
        return GeneratedPassword(
            generateRandomCharArray(SecureRandom(), passwordFilters),
            strengthInBits
        )
    }

    private fun generateRandomCharArray(random: Random, passwordFilters: PasswordFilters): CharArray {
        val randomCharArray = CharArray(passwordFilters.length)
        val positions = (0 until passwordFilters.length).toMutableList()

        // Allocate appropriate memory for the password.
        var requiredCharactersLeft = passwordFilters.getRequiredCharactersLeft()

        // Build the password.
        for (i in 0 until passwordFilters.length) {
            val selectableChars = if (requiredCharactersLeft < passwordFilters.length - i) {
                // choose from any group at random
                passwordFilters.getSelectableChars()
            } else {
                // choose only from a group that we need to satisfy a minimum for.
                passwordFilters.getSelectableCharsForNeed()
            }

            // Now that the string is built, get the next random character.
            val nextChar = selectableChars[random.nextInt(selectableChars.length)]

            // Put at random position
            val posIndex = random.nextInt(positions.size)
            val randomStringIndex = positions.removeAt(posIndex)
            randomCharArray[randomStringIndex] = nextChar

            // Now figure out where it came from, and decrement the appropriate minimum value
            passwordFilters.getFilterThatContainsChar(nextChar)?.let {
                if (it.minCharsNeeded > 0) {
                    it.minCharsNeeded--
                    requiredCharactersLeft--
                }
            }
        }
        return randomCharArray
    }

    /**
     * @property strengthInBits The number of bits an attacker who knows the options has to guess
     */
    class GeneratedPassword(val password: CharArray, val strengthInBits: Int)

    private data class Filter(var chars: String,
                              var minCharsNeeded: Int)

    private class PasswordFilters {
        var length: Int = 0
        var ignoreChars = ""
        val filters = mutableListOf<Filter>()

        /**
         * Each character belongs to one filter only, so all characters are equally likely
         */
        fun addFilter(chars: String, atLeastOne: Boolean) {
            val newChars = chars.toSet()
                .filterNot { char -> char in ignoreChars || filters.any { char in it.chars } }
                .joinToString("")
            if (newChars.isNotEmpty())
                filters.add(Filter(newChars, if (atLeastOne) 1 else 0))
        }

        /**
         * Binary logarithm, rounded down, of the number of passwords that these filters allow.
         * Passwords without a character of a required filter are excluded (inclusion-exclusion).
         * 0 if the password is too short to hold all the required characters.
         */
        fun strengthInBits(): Int {
            val total = filters.sumOf { it.chars.length }
            val required = filters.filter { it.minCharsNeeded > 0 }.map { it.chars.length }
            if (length < required.size || total == 0) return 0
            var count = BigInteger.ZERO
            for (subset in 0 until (1 shl required.size)) {
                val excluded = required.filterIndexed { index, _ -> subset shr index and 1 == 1 }
                val term = (total - excluded.sum()).toBigInteger().pow(length)
                count = if (excluded.size % 2 == 0) count + term else count - term
            }
            return maxOf(count.bitLength() - 1, 0)
        }

        fun getRequiredCharactersLeft(): Int {
            var charsRequired = 0
            filters.forEach {
                charsRequired += it.minCharsNeeded
            }
            return charsRequired
        }

        fun getSelectableChars(): String {
            val stringBuilder = StringBuilder()
            filters.forEach {
                stringBuilder.append(it.chars)
            }
            return stringBuilder.toString()
        }

        fun getFilterThatContainsChar(char: Char): Filter? {
            return filters.find { it.chars.contains(char) }
        }

        fun getSelectableCharsForNeed(): String {
            val selectableChars = StringBuilder()
            // choose only from a group that we need to satisfy a minimum for.
            filters.forEach {
                if (it.minCharsNeeded > 0) {
                    selectableChars.append(it.chars)
                }
            }
            return selectableChars.toString()
        }
    }

    companion object {
        private const val UPPERCASE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        private const val LOWERCASE_CHARS = "abcdefghijklmnopqrstuvwxyz"
        internal const val DIGIT_CHARS = "0123456789"
        internal const val MINUS_CHAR = "-"
        internal const val UNDERLINE_CHAR = "_"
        private const val SPACE_CHAR = " "
        internal const val SPECIAL_CHARS = "&/,^@.#:%\\='$!?*`;+\"|~"
        internal const val BRACKET_CHARS = "[]{}()<>"
        private const val AMBIGUOUS_CHARS = "iI|lLoO01"

        // From KeePassXC code https://github.com/keepassxreboot/keepassxc/pull/538
        internal fun extendedChars(): String {
            val charSet = StringBuilder()
            // [U+0080, U+009F] are C1 control characters,
            // U+00A0 is non-breaking space
            run {
                var ch = '\u00A1'
                while (ch <= '\u00AC') {
                    charSet.append(ch)
                    ++ch
                }
            }
            // U+00AD is soft hyphen (format character)
            var ch = '\u00AE'
            while (ch < '\u00FF') {
                charSet.append(ch)
                ++ch
            }
            charSet.append('\u00FF')
            return charSet.toString()
        }
    }
}
