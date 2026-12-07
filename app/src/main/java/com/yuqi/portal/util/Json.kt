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
}
