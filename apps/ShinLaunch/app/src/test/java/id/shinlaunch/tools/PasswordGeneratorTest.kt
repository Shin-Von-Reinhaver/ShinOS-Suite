package id.shinlaunch.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorTest {
    @Test
    fun generatedPasswordHasRequestedLengthAndAllCharacterClasses() {
        val password = generateSecurePassword(32)

        assertEquals(32, password.length)
        assertTrue(password.any { it in 'A'..'Z' })
        assertTrue(password.any { it in 'a'..'z' })
        assertTrue(password.any { it in '2'..'9' })
        assertTrue(password.any { it in "!@#$%&*+-_" })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsLengthOutsideTheUiRange() {
        generateSecurePassword(7)
    }
}
