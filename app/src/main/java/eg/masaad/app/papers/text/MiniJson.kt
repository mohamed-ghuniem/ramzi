package eg.masaad.app.papers.text

/**
 * A very small JSON reader, so the module carries no serialisation dependency
 * and cannot collide with whatever the app already uses. Handles objects,
 * arrays, strings, numbers, booleans and null.
 */
object MiniJson {

    fun parse(text: String): Any? {
        val p = Cursor(text)
        p.skipSpace()
        val v = p.value()
        p.skipSpace()
        return v
    }

    @Suppress("UNCHECKED_CAST")
    fun obj(v: Any?): Map<String, Any?> = v as? Map<String, Any?> ?: emptyMap()

    @Suppress("UNCHECKED_CAST")
    fun arr(v: Any?): List<Any?> = v as? List<Any?> ?: emptyList()

    fun str(v: Any?): String? = v as? String

    fun num(v: Any?): Double? = when (v) {
        is Double -> v
        is Int -> v.toDouble()
        is Long -> v.toDouble()
        else -> null
    }

    fun int(v: Any?): Int? = num(v)?.toInt()

    private class Cursor(val s: String) {
        var i = 0

        fun skipSpace() {
            while (i < s.length && s[i].isWhitespace()) i++
        }

        fun value(): Any? {
            skipSpace()
            if (i >= s.length) return null
            return when (s[i]) {
                '{' -> objectValue()
                '[' -> arrayValue()
                '"' -> stringValue()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> numberValue()
            }
        }

        fun expect(word: String) {
            require(s.startsWith(word, i)) { "bad json at $i" }
            i += word.length
        }

        fun objectValue(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            i++ // {
            skipSpace()
            if (i < s.length && s[i] == '}') { i++; return out }
            while (i < s.length) {
                skipSpace()
                val key = stringValue()
                skipSpace()
                require(i < s.length && s[i] == ':') { "expected : at $i" }
                i++
                out[key] = value()
                skipSpace()
                if (i < s.length && s[i] == ',') { i++; continue }
                if (i < s.length && s[i] == '}') { i++; break }
                break
            }
            return out
        }

        fun arrayValue(): List<Any?> {
            val out = ArrayList<Any?>()
            i++ // [
            skipSpace()
            if (i < s.length && s[i] == ']') { i++; return out }
            while (i < s.length) {
                out.add(value())
                skipSpace()
                if (i < s.length && s[i] == ',') { i++; continue }
                if (i < s.length && s[i] == ']') { i++; break }
                break
            }
            return out
        }

        fun stringValue(): String {
            skipSpace()
            require(i < s.length && s[i] == '"') { "expected string at $i" }
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i]
                when {
                    c == '"' -> { i++; return sb.toString() }
                    c == '\\' -> {
                        i++
                        when (val e = s[i]) {
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                val hex = s.substring(i + 1, i + 5)
                                sb.append(hex.toInt(16).toChar())
                                i += 4
                            }
                            else -> sb.append(e)
                        }
                        i++
                    }
                    else -> { sb.append(c); i++ }
                }
            }
            return sb.toString()
        }

        fun numberValue(): Double {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "-+.eE")) i++
            return s.substring(start, i).toDouble()
        }
    }
}
