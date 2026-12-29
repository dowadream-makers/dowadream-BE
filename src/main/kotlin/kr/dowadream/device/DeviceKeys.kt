package kr.dowadream.device

import java.security.MessageDigest
import java.security.SecureRandom

/** 장치 ID·키 만들기 (키 원문은 저장하지 않고 SHA-256만) */
object DeviceKeys {
    private const val CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    private val random = SecureRandom()

    fun newKey(): String = (1..32).map { CHARS[random.nextInt(CHARS.length)] }.joinToString("")

    fun nextId(hospitalId: Long, existing: List<String>): String {
        val prefix = "h$hospitalId-"
        val max = existing.filter { it.startsWith(prefix) }.mapNotNull { it.removePrefix(prefix).toIntOrNull() }.maxOrNull() ?: 0
        return "$prefix${max + 1}"
    }

    fun hash(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
}
