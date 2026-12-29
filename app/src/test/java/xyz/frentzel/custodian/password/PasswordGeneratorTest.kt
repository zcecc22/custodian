package xyz.frentzel.custodian.password

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PasswordGeneratorTest {

    private val generator = PasswordGenerator(
        ApplicationProvider.getApplicationContext<Context>().resources
    )

    private fun generate(
        length: Int,
        upperCase: Boolean = false,
        lowerCase: Boolean = false,
        digits: Boolean = false,
        considerChars: String = "",
        ignoreChars: String = "",
        atLeastOne: Boolean = false,
        excludeAmbiguous: Boolean = false
    ) = generator.generatePassword(
        length, upperCase, lowerCase, digits,
        minus = false, underline = false, space = false,
        specials = false, brackets = false, extended = false,
        considerChars, ignoreChars, atLeastOne, excludeAmbiguous
    )

    @Test
    fun strengthCountsThePossiblePasswords() {
        // 10^4 = 10000 passwords, 13.3 bits
        assertEquals(13, generate(4, digits = true).strengthInBits)
        // 62^20, 119.1 bits
        assertEquals(119, generate(20, upperCase = true, lowerCase = true, digits = true).strengthInBits)
    }

    @Test
    fun strengthExcludesPasswordsWithoutARequiredCharacter() {
        // A digit and a lower case letter in either order: 2 * 10 * 26 = 520, 9.02 bits
        assertEquals(9, generate(2, lowerCase = true, digits = true, atLeastOne = true).strengthInBits)
        // Too short to hold one of each
        assertEquals(0, generate(1, lowerCase = true, digits = true, atLeastOne = true).strengthInBits)
    }

    @Test
    fun repeatedCharactersDoNotAddStrength() {
        assertEquals(13, generate(4, digits = true, considerChars = "0011").strengthInBits)
        assertEquals(4, generate(4, considerChars = "abab").strengthInBits)
    }

    @Test
    fun optionsAreRespected() {
        repeat(200) {
            val password = generate(
                8, upperCase = true, lowerCase = true, digits = true,
                ignoreChars = "xyz", atLeastOne = true, excludeAmbiguous = true
            ).password
            assertEquals(8, password.size)
            assertTrue(password.any { it.isUpperCase() })
            assertTrue(password.any { it.isLowerCase() })
            assertTrue(password.any { it.isDigit() })
            assertTrue(password.none { it in "xyziI|lLoO01" })
        }
    }
}
