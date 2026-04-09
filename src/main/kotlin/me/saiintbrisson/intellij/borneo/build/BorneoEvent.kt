package me.saiintbrisson.intellij.borneo.build

data class BorneoEvent(
    val event: String,
    val key: String? = null,
    val msg: String? = null,
    val data: String? = null,
) {
    companion object {
        private val FIELD_PATTERN = Regex(""""(\w+)"\s*:\s*"((?:[^"\\]|\\.)*)"""")

        fun parse(line: String): BorneoEvent? {
            return try {
                val trimmed = line.trim()
                if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null

                val fields = mutableMapOf<String, String>()
                for (match in FIELD_PATTERN.findAll(trimmed)) {
                    fields[match.groupValues[1]] = match.groupValues[2]
                        .replace("\\\"", "\"")
                        .replace("\\\\", "\\")
                        .replace("\\n", "\n")
                        .replace("\\t", "\t")
                }

                BorneoEvent(
                    event = fields["event"] ?: return null,
                    key = fields["key"],
                    msg = fields["msg"],
                    data = fields["data"],
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
