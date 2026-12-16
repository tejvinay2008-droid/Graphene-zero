package com.echo.musicplayer.ai.util

/**
 * Lightweight, zero-dependency JSON parser for Kotlin Multiplatform.
 * Supports standard JSON (RFC 8259) across Android, WasmJs, and JVM.
 */
sealed class JsonElement {
    data class JsonObject(val map: Map<String, JsonElement>) : JsonElement() {
        fun getString(key: String): String? = (map[key] as? JsonPrimitive)?.asString
        fun getInt(key: String): Int? = (map[key] as? JsonPrimitive)?.asInt
        fun getLong(key: String): Long? = (map[key] as? JsonPrimitive)?.asLong
        fun getDouble(key: String): Double? = (map[key] as? JsonPrimitive)?.asDouble
        fun getBoolean(key: String): Boolean? = (map[key] as? JsonPrimitive)?.asBoolean
        fun getObject(key: String): JsonObject? = map[key] as? JsonObject
        fun getArray(key: String): JsonArray? = map[key] as? JsonArray
    }

    data class JsonArray(val list: List<JsonElement>) : JsonElement() {
        val size: Int get() = list.size
        operator fun get(index: Int): JsonElement? = list.getOrNull(index)
        val firstObject: JsonObject? get() = list.firstOrNull() as? JsonObject
        fun mapObjects(): List<JsonObject> = list.mapNotNull { it as? JsonObject }
    }

    data class JsonPrimitive(val raw: Any?) : JsonElement() {
        val asString: String? get() = raw?.toString()
        val asInt: Int? get() = when (raw) {
            is Number -> raw.toInt()
            is String -> raw.toIntOrNull()
            else -> null
        }
        val asLong: Long? get() = when (raw) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull()
            else -> null
        }
        val asDouble: Double? get() = when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull()
            else -> null
        }
        val asBoolean: Boolean? get() = when (raw) {
            is Boolean -> raw
            is String -> raw.toBooleanStrictOrNull()
            else -> null
        }
    }
}

object MiniJson {
    fun parse(json: String): JsonElement? {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return null
        val parser = Parser(trimmed)
        return try {
            parser.parseValue()
        } catch (_: Exception) {
            null
        }
    }

    fun parseObject(json: String): JsonElement.JsonObject? = parse(json) as? JsonElement.JsonObject

    private class Parser(private val src: String) {
        private var pos = 0

        private fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) {
                pos++
            }
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun next(): Char = if (pos < src.length) src[pos++] else '\u0000'

        fun parseValue(): JsonElement? {
            skipWhitespace()
            return when (peek()) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonElement.JsonPrimitive(parseString())
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> parseNumber()
            }
        }

        private fun parseObject(): JsonElement.JsonObject {
            next() // consume '{'
            val map = mutableMapOf<String, JsonElement>()
            skipWhitespace()
            if (peek() == '}') {
                next()
                return JsonElement.JsonObject(map)
            }
            while (pos < src.length) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                if (peek() == ':') next()
                val value = parseValue() ?: JsonElement.JsonPrimitive(null)
                map[key] = value
                skipWhitespace()
                val c = next()
                if (c == '}') break
                if (c != ',') break
            }
            return JsonElement.JsonObject(map)
        }

        private fun parseArray(): JsonElement.JsonArray {
            next() // consume '['
            val list = mutableListOf<JsonElement>()
            skipWhitespace()
            if (peek() == ']') {
                next()
                return JsonElement.JsonArray(list)
            }
            while (pos < src.length) {
                val value = parseValue()
                if (value != null) list.add(value)
                skipWhitespace()
                val c = next()
                if (c == ']') break
                if (c != ',') break
            }
            return JsonElement.JsonArray(list)
        }

        private fun parseString(): String {
            if (peek() == '"') next()
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = next()
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos < src.length) {
                            when (val esc = next()) {
                                '"' -> sb.append('"')
                                '\\' -> sb.append('\\')
                                '/' -> sb.append('/')
                                'b' -> sb.append('\b')
                                'f' -> sb.append('\u000C')
                                'n' -> sb.append('\n')
                                'r' -> sb.append('\r')
                                't' -> sb.append('\t')
                                'u' -> {
                                    if (pos + 4 <= src.length) {
                                        val hex = src.substring(pos, pos + 4)
                                        pos += 4
                                        val code = hex.toIntOrNull(16) ?: 0
                                        sb.append(code.toChar())
                                    }
                                }
                                else -> sb.append(esc)
                            }
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseNumber(): JsonElement.JsonPrimitive {
            val start = pos
            if (peek() == '-') next()
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.' || src[pos] == 'e' || src[pos] == 'E' || src[pos] == '+' || src[pos] == '-')) {
                next()
            }
            val numStr = src.substring(start, pos)
            return if (numStr.contains('.') || numStr.contains('e') || numStr.contains('E')) {
                JsonElement.JsonPrimitive(numStr.toDoubleOrNull() ?: 0.0)
            } else {
                JsonElement.JsonPrimitive(numStr.toLongOrNull() ?: 0L)
            }
        }

        private fun parseBoolean(): JsonElement.JsonPrimitive {
            return if (src.startsWith("true", pos)) {
                pos += 4
                JsonElement.JsonPrimitive(true)
            } else if (src.startsWith("false", pos)) {
                pos += 5
                JsonElement.JsonPrimitive(false)
            } else {
                JsonElement.JsonPrimitive(null)
            }
        }

        private fun parseNull(): JsonElement.JsonPrimitive {
            if (src.startsWith("null", pos)) {
                pos += 4
            }
            return JsonElement.JsonPrimitive(null)
        }
    }
}
