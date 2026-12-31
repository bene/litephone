package dev.bene.litephone

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The one way back. A new key is made every time the phone is locked and shown once; the phone itself
 * keeps only a hash. It is 80 random bits, so guessing is hopeless and needs no waiting time.
 */
object Key {
    const val LENGTH = 16

    /** Without I, L, O and U, which are easily misread when copied by hand. */
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private val random = SecureRandom()

    fun create(): String = String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] })

    fun salt(): ByteArray = ByteArray(16).also(random::nextBytes)

    fun hash(key: String, salt: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").run {
            update(salt)
            digest(key.toByteArray())
        }

    /** Typed text as key characters: any case, any spacing, and the misreadings put right. */
    fun clean(typed: String): String = typed.uppercase(java.util.Locale.ROOT).map {
        when (it) {
            'O' -> '0'
            'I', 'L' -> '1'
            else -> it
        }
    }.filter { it in ALPHABET }.take(LENGTH).joinToString("")

    /** Four groups of four. */
    fun groups(key: String): List<String> = key.chunked(4)
}
