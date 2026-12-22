package com.qian.emooo.data

import org.json.JSONArray
import org.json.JSONObject

fun JSONObject.stringOr(key: String, default: String = ""): String {
    if (!has(key) || isNull(key)) return default
    return optString(key, default)
}

fun JSONObject.stringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "")
}

fun JSONObject.numberOr(key: String, default: Double): Double {
    if (!has(key) || isNull(key)) return default
    return optDouble(key, default).let { if (it.isNaN()) default else it }
}

fun JSONObject.numberOrNull(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val v = optDouble(key, Double.NaN)
    return if (v.isNaN()) null else v
}

fun JSONObject.intOr(key: String, default: Int): Int {
    if (!has(key) || isNull(key)) return default
    return optInt(key, default)
}

fun JSONObject.boolOr(key: String, default: Boolean): Boolean {
    if (!has(key) || isNull(key)) return default
    return optBoolean(key, default)
}

fun JSONObject.stringList(key: String): List<String> {
    if (!has(key) || isNull(key)) return emptyList()
    val arr = optJSONArray(key) ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        if (arr.isNull(i)) null else arr.opt(i)?.toString()
    }
}

fun JSONObject.intList(key: String): List<Int> {
    if (!has(key) || isNull(key)) return emptyList()
    val arr = optJSONArray(key) ?: return emptyList()
    return (0 until arr.length()).map { arr.optInt(it) }
}

fun JSONObject.obj(key: String): JSONObject? {
    if (!has(key) || isNull(key)) return null
    return optJSONObject(key)
}

fun JSONObject.array(key: String): JSONArray? {
    if (!has(key) || isNull(key)) return null
    return optJSONArray(key)
}

fun JSONObject.dimensionMap(key: String = "dimensions"): Map<String, Double> {
    val obj = obj(key) ?: return emptyMap()
    val result = LinkedHashMap<String, Double>()
    for (k in obj.keys()) {
        val v = obj.optDouble(k, Double.NaN)
        if (!v.isNaN() && v >= 0) result[k] = v
    }
    return result
}

fun JSONArray.objects(): List<JSONObject> {
    val out = ArrayList<JSONObject>(length())
    for (i in 0 until length()) {
        optJSONObject(i)?.let { out.add(it) }
    }
    return out
}

fun JSONArray.strings(): List<String> {
    val out = ArrayList<String>(length())
    for (i in 0 until length()) {
        if (!isNull(i)) out.add(opt(i).toString())
    }
    return out
}

/** 把任意 JSON 值转换成 Kotlin 原生类型，便于统一判题。 */
fun Any?.jsonValue(): Any? = when {
    this == null || this === JSONObject.NULL -> null
    this is JSONObject -> {
        val map = LinkedHashMap<String, Any?>()
        for (k in keys()) map[k] = opt(k).jsonValue()
        map
    }
    this is JSONArray -> (0 until length()).map { opt(it).jsonValue() }
    this is Number -> toDouble()
    else -> this
}
