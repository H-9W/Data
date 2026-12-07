package com.yuqi.portal.util

import java.util.Locale

/**
 * 1.5：极简 JSON 序列化。
 *
 * 门户接口原先直接拼 `org.json.JSONObject`，那套实现在单元测试里只是桩、跑不起来，
 * 也没法验证转义。这里只覆盖接口真正用到的「对象 + 字符串/数字/布尔/null」，
 * 把转义规则写死：引号、反斜杠、换行、制表符与所有控制字符都会转义。
 */
object Json {

    fun obj(vararg fields: Pair<String, Any?>): String = buildString(fields.size * 24) {
        append('{')
        fields.forEachIndexed { index, (key, value) ->
            if (index > 0) append(',')
            appendString(key)
            append(':')
            appendValue(value)
        }
        append('}')
    }

    private fun StringBuilder.appendValue(value: Any?) = when (value) {
        null -> append("null")
        is Boolean, is Int, is Long -> append(value.toString())
        is Double -> append(
            if (value.isFinite()) value.toString() else "null"
        )
        else -> appendString(value.toString())
    }

    private fun StringBuilder.appendString(value: String) {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c < ' ') {
                    append(String.format(Locale.US, "\\u%04x", c.code))
                } else {
                    append(c)
                }
            }
        }
        append('"')
    }

    /**
     * 1.5.1：极简 JSON 解析，供「检查 GitHub 更新」读取 Releases 接口。
     *
     * 不引入第三方解析库（本机拉不到 Maven Central 的新依赖），也不依赖 `org.json`
     * （那套实现在 JVM 单测里只是桩）。只解析标准 JSON：对象转 `Map`、数组转 `List`、
     * 数字统一转 `Double`，字符串支持 `\uXXXX` 转义。解析失败抛 [IllegalArgumentException]。
     */
    fun parse(text: String): Any? = Parser(text).parseDocument()

    private class Parser(private val text: String) {
        private var pos = 0

        fun parseDocument(): Any? {
            val value = parseValue()
            skipWhitespace()
            if (pos != text.length) throw IllegalArgumentException("JSON 尾部有多余内容，位置 $pos")
            return value
        }

        private fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= text.length) throw IllegalArgumentException("JSON 意外结束")
            return when (val c = text[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                else -> if (c == '-' || c.isDigit()) parseNumber() else {
                    throw IllegalArgumentException("非法 JSON 字符 '$c'，位置 $pos")
                }
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                map[key] = parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }

                    else -> throw IllegalArgumentException("对象缺少逗号或右括号，位置 $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }

                    else -> throw IllegalArgumentException("数组缺少逗号或右括号，位置 $pos")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (true) {
                if (pos >= text.length) throw IllegalArgumentException("字符串未闭合")
                when (val c = text[pos++]) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val esc = text.getOrNull(pos++) ?: throw IllegalArgumentException("转义未完成")
                        when (esc) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = text.getOrNull(pos)?.let { text.substring(pos, (pos + 4).coerceAtMost(text.length)) }
                                val code = hex?.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("\\u 转义非法，位置 $pos")
                                sb.append(code.toChar())
                                pos += 4
                            }

                            else -> throw IllegalArgumentException("未知转义 \\$esc")
                        }
                    }

                    else -> sb.append(c)
                }
            }
        }

        private fun parseNumber(): Double {
            val start = pos
            if (peek() == '-') pos++
            while (pos < text.length && (text[pos].isDigit() || text[pos] in ".eE+-")) pos++
            val raw = text.substring(start, pos)
            return raw.toDoubleOrNull() ?: throw IllegalArgumentException("非法数字 '$raw'")
        }

        private fun parseLiteral(word: String, value: Any?): Any? {
            if (!text.startsWith(word, pos)) throw IllegalArgumentException("非法字面量，位置 $pos")
            pos += word.length
            return value
        }

        private fun skipWhitespace() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = text.getOrNull(pos)

        private fun expect(c: Char) {
            if (peek() != c) throw IllegalArgumentException("期望 '$c'，位置 $pos")
            pos++
        }
    }
}
