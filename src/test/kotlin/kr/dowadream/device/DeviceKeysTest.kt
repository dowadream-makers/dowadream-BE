package kr.dowadream.device

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DeviceKeysTest {
    @Test
    fun `새 키는 영문 숫자 32자이고 매번 다르다`() {
        val a = DeviceKeys.newKey()
        assertEquals(32, a.length)
        assertTrue(a.all { it.isLetterOrDigit() && it.code < 128 })
        assertNotEquals(a, DeviceKeys.newKey())
    }

    @Test
    fun `장치 ID는 그 병원 가장 큰 번호 다음`() {
        assertEquals("h5-4", DeviceKeys.nextId(5, listOf("h5-1", "h5-3", "demo-1")))
    }

    @Test
    fun `첫 장치는 1번`() {
        assertEquals("h7-1", DeviceKeys.nextId(7, emptyList()))
    }

    @Test
    fun `해시는 소문자 SHA-256 16진수`() {
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", DeviceKeys.hash("hello"))
    }
}
