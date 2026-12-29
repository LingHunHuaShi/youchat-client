package com.zzh.youchat.data.local

/**
 * Produces FTS4-compatible tokens for both English/ASCII words and CJK text (unigrams + bigrams)
 * without requiring FTS5 trigram extension (works on Android minSdk 26, iOS 15+, and JVM SQLite).
 */
object SearchTokenizer {

    fun tokenizeForIndex(raw: String): String {
        val cleaned = raw.trim().lowercase()
        if (cleaned.isEmpty()) return ""

        val tokens = LinkedHashSet<String>()
        val asciiBuf = StringBuilder()
        val cjkBuf = StringBuilder()

        fun flushAscii() {
            if (asciiBuf.isNotEmpty()) {
                tokens.add(asciiBuf.toString())
                asciiBuf.setLength(0)
            }
        }

        fun flushCjk() {
            if (cjkBuf.isNotEmpty()) {
                val s = cjkBuf.toString()
                for (i in s.indices) {
                    tokens.add(s[i].toString())
                    if (i + 1 < s.length) {
                        tokens.add(s.substring(i, i + 2))
                    }
                }
                cjkBuf.setLength(0)
            }
        }

        for (ch in cleaned) {
            when {
                isCjk(ch) -> {
                    flushAscii()
                    cjkBuf.append(ch)
                }
                ch.isLetterOrDigit() -> {
                    flushCjk()
                    asciiBuf.append(ch)
                }
                else -> {
                    flushAscii()
                    flushCjk()
                }
            }
        }
        flushAscii()
        flushCjk()
        return tokens.joinToString(" ")
    }

    fun buildFtsQuery(rawQuery: String): String? {
        val cleaned = rawQuery.trim().lowercase()
        if (cleaned.isEmpty()) return null

        val parts = LinkedHashSet<String>()
        val asciiBuf = StringBuilder()
        val cjkBuf = StringBuilder()

        fun flushAscii() {
            if (asciiBuf.isNotEmpty()) {
                val w = asciiBuf.toString()
                if (w.length >= 2) {
                    parts.add("$w*")
                } else {
                    parts.add(w)
                }
                asciiBuf.setLength(0)
            }
        }

        fun flushCjk() {
            if (cjkBuf.isNotEmpty()) {
                val s = cjkBuf.toString()
                if (s.length == 1) {
                    parts.add(s)
                } else {
                    for (i in 0 until s.length - 1) {
                        parts.add(s.substring(i, i + 2))
                    }
                }
                cjkBuf.setLength(0)
            }
        }

        for (ch in cleaned) {
            when {
                isCjk(ch) -> {
                    flushAscii()
                    cjkBuf.append(ch)
                }
                ch.isLetterOrDigit() -> {
                    flushCjk()
                    asciiBuf.append(ch)
                }
                else -> {
                    flushAscii()
                    flushCjk()
                }
            }
        }
        flushAscii()
        flushCjk()
        if (parts.isEmpty()) return null
        return parts.joinToString(" ")
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||
            code in 0x3400..0x4DBF ||
            code in 0x3040..0x30FF ||
            code in 0xAC00..0xD7AF
    }
}
