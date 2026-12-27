package id.shinlaunch.tools

import java.security.SecureRandom

private const val UPPERCASE = "ABCDEFGHJKLMNPQRSTUVWXYZ"
private const val LOWERCASE = "abcdefghijkmnopqrstuvwxyz"
private const val DIGITS = "23456789"
private const val SYMBOLS = "!@#$%&*+-_"
private const val ALL_CHARACTERS = UPPERCASE + LOWERCASE + DIGITS + SYMBOLS

/** Generates a local password with at least one character from every supported class. */
internal fun generateSecurePassword(length: Int, random: SecureRandom = SecureRandom()): String {
    require(length in 8..48) { "Panjang kata sandi harus antara 8 dan 48 karakter." }

    val characters = CharArray(length)
    val requiredPools = listOf(UPPERCASE, LOWERCASE, DIGITS, SYMBOLS)
    var index = 0

    requiredPools.forEach { pool ->
        characters[index++] = pool[random.nextInt(pool.length)]
    }
    while (index < length) {
        characters[index++] = ALL_CHARACTERS[random.nextInt(ALL_CHARACTERS.length)]
    }

    for (last in characters.lastIndex downTo 1) {
        val other = random.nextInt(last + 1)
        val current = characters[last]
        characters[last] = characters[other]
        characters[other] = current
    }
    return characters.concatToString()
}
