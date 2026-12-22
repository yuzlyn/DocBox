package com.yuzlyn.docbox.desktop.http

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue

/** HTTP 层的 JSON 编解码。 */
object Json {

    val mapper: ObjectMapper =
        jacksonObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false)
            .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false)

    fun write(value: Any?): String = mapper.writeValueAsString(value)

    fun readMap(body: String): Map<String, Any?> {
        if (body.isBlank()) return emptyMap()
        return mapper.readValue(body)
    }
}

/** 把请求体里的值转成需要的类型，容忍 JSON 数字统一是 Int/Double 的差异。 */
fun Map<String, Any?>.str(key: String): String? =
    this[key]?.toString()?.takeIf { it.isNotBlank() && it != "null" }

fun Map<String, Any?>.int(key: String, default: Int = 0): Int =
    when (val value = this[key]) {
        null -> default
        is Number -> value.toInt()
        else -> value.toString().toIntOrNull() ?: default
    }

fun Map<String, Any?>.long(key: String, default: Long = 0L): Long =
    when (val value = this[key]) {
        null -> default
        is Number -> value.toLong()
        else -> value.toString().toLongOrNull() ?: default
    }

fun Map<String, Any?>.double(key: String, default: Double = 0.0): Double =
    when (val value = this[key]) {
        null -> default
        is Number -> value.toDouble()
        else -> value.toString().toDoubleOrNull() ?: default
    }

fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean =
    when (val value = this[key]) {
        null -> default
        is Boolean -> value
        else -> value.toString().toBooleanStrictOrNull() ?: default
    }

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.list(key: String): List<Any?> = this[key] as? List<Any?> ?: emptyList()
