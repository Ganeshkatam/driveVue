package com.drivevue.core.security.crypto

/**
 * Platform-independent Base64 encoder and decoder.
 * Runs seamlessly on JVM (JUnit tests) and on Android without depending on android.util.Base64 stubs.
 */
object SafeBase64 {
    private const val STANDARD_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val URL_SAFE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun encode(bytes: ByteArray, urlSafe: Boolean = true): String {
        val alphabet = if (urlSafe) URL_SAFE_CHARS else STANDARD_CHARS
        val sb = StringBuilder((bytes.size * 4 + 2) / 3)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else -1

            val c0 = b0 ushr 2
            val c1 = ((b0 and 0x03) shl 4) or if (b1 >= 0) (b1 ushr 4) else 0
            sb.append(alphabet[c0])
            sb.append(alphabet[c1])

            if (b1 >= 0) {
                val c2 = ((b1 and 0x0F) shl 2) or if (b2 >= 0) (b2 ushr 6) else 0
                sb.append(alphabet[c2])
            } else {
                sb.append('=')
            }

            if (b2 >= 0) {
                val c3 = b2 and 0x3F
                sb.append(alphabet[c3])
            } else {
                sb.append('=')
            }
            i += 3
        }
        return sb.toString()
    }

    fun decode(string: String): ByteArray {
        val clean = string.trim().replace("=", "")
        val result = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bitsCollected = 0

        for (char in clean) {
            val value = when (char) {
                in 'A'..'Z' -> char - 'A'
                in 'a'..'z' -> char - 'a' + 26
                in '0'..'9' -> char - '0' + 52
                '+', '-' -> 62
                '/', '_' -> 63
                else -> continue
            }
            buffer = (buffer shl 6) or value
            bitsCollected += 6
            if (bitsCollected >= 8) {
                bitsCollected -= 8
                result.write((buffer ushr bitsCollected) and 0xFF)
            }
        }
        return result.toByteArray()
    }
}

