package me.devnatan.borneo.intellij.build

// FIXME: This is an ad-hoc "JSON parser" that regexes out `"key":"value"` pairs. It breaks on
//  values containing escaped quotes mid-string in unusual orderings, ignores numeric/boolean/null
//  fields, and silently drops nested objects/arrays. Replace with the Jackson or kotlinx.serialization
//  instance IntelliJ already bundles (com.intellij.util.io.json / com.fasterxml.jackson). Once
//  that lands, extend BorneoEvent with structured `progress`, `total`, and `phase` fields instead
//  of overloading `msg` with regex-parsed counts (see RESOLVE_TOTAL_PATTERN in BorneoProjectResolver).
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
