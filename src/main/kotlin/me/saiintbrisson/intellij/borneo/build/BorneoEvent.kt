package me.saiintbrisson.intellij.borneo.build

import com.google.gson.Gson
import com.google.gson.JsonObject

data class BorneoEvent(
    val event: String,
    val key: String? = null,
    val msg: String? = null,
    val data: String? = null,
) {
    companion object {
        private val gson = Gson()

        fun parse(line: String): BorneoEvent? {
            return try {
                val obj = gson.fromJson(line, JsonObject::class.java) ?: return null
                BorneoEvent(
                    event = obj.get("event")?.asString ?: return null,
                    key = obj.get("key")?.asString,
                    msg = obj.get("msg")?.asString,
                    data = obj.get("data")?.asString,
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
