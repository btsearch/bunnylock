package dev.ririxi.bunnylock.core

import org.json.JSONArray
import org.json.JSONObject

fun JSONArray.toIntList(): List<Int> = List(length()) { getInt(it) }

fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

fun JSONObject.intList(key: String): List<Int>? = optJSONArray(key)?.toIntList()

fun JSONObject.intOrNull(key: String): Int? = if (has(key) && !isNull(key)) getInt(key) else null
