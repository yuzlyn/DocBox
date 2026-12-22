package com.yuzlyn.mdeditor.data

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.google.gson.Strictness
import com.google.gson.stream.JsonToken
import java.io.IOException

/** 更新資訊與辭書接受單一 JSON 值。維持 Map、List、Double 的資料格式。 */
internal object BoundedJson {
    private const val MAX_DEPTH = 32
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).create()

    fun parse(text: String): Any? =
        try {
            gson.newJsonReader(text.reader()).use { reader ->
                reader.setNestingLimit(MAX_DEPTH)
                val result: Any? = gson.fromJson(reader, Any::class.java)
                result.takeIf { reader.peek() == JsonToken.END_DOCUMENT }
            }
        } catch (_: JsonParseException) {
            null
        } catch (_: IOException) {
            null
        }
}
