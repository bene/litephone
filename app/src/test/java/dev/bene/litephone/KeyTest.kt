package dev.bene.litephone

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KeyTest {
    @Test
    fun `a new key survives being typed exactly as shown`() = repeat(1_000) {
        val key = Key.create()
        assertEquals(Key.LENGTH, key.length)
        assertEquals(key, Key.clean(Key.groups(key).joinToString(" ")))
        assertEquals(key, Key.clean(Key.groups(key).joinToString("-").lowercase()))
    }

    @Test
    fun `letters that are easily misread count as the digit they look like`() {
        assertEquals("0111", Key.clean("oIl1"))
    }

    @Test
    fun `only the key itself has the right hash`() {
        val key = Key.create()
        val salt = Key.salt()
        val hash = Key.hash(key, salt)
        assertArrayEquals(hash, Key.hash(Key.clean(key.lowercase()), salt))

        key.indices.forEach { i ->
            val wrong = key.replaceRange(i, i + 1, if (key[i] == '7') "8" else "7")
            assertFalse(hash.contentEquals(Key.hash(wrong, salt)))
        }
        assertFalse(hash.contentEquals(Key.hash(key, Key.salt())))
        assertFalse(hash.contentEquals(Key.hash("", salt)))
    }
}
