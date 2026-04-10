package me.devnatan.borneo.intellij.kdl

import java.lang.Long

// TODO: This hand-rolled parser only covers the subset of KDL used by borneo.kdl/borneo.lock.
//  Missing spec features: raw strings (r#"..."#), multi-line strings, line continuations (`\`),
//  slash-dash node/prop commenting (`/-`), type annotations `(type)value`, and KDL v2 semantics.
// TODO: Track (line, column) while advancing so error messages point to a real source location
//  instead of a raw character offset. This will also be required once we wire KdlParser into the
//  PSI layer (see BorneoParserDefinition).
class KdlParser private constructor(private val input: String) {
    private var pos: Int = 0

    companion object {
        fun parse(input: String): KdlDocument {
            val parser = KdlParser(input)
            val nodes = parser.parseNodes()
            return KdlDocument(nodes)
        }
    }

    private fun parseNodes(): List<KdlNode> {
        val nodes = mutableListOf<KdlNode>()
        while (true) {
            skipWhitespaceAndComments()
            if (pos >= input.length) break
            if (peek() == '}') break
            val node = parseNode() ?: continue
            nodes.add(node)
        }
        return nodes
    }

    private fun parseNode(): KdlNode? {
        skipWhitespaceAndComments()
        if (pos >= input.length) return null

        val name = parseNodeName() ?: return null

        val arguments = mutableListOf<KdlValue>()
        val properties = mutableMapOf<String, KdlValue>()
        var children: List<KdlNode> = emptyList()

        while (pos < input.length) {
            skipInlineWhitespace()
            if (pos >= input.length) break
            val c = peek()

            if (c == '\n' || c == '\r' || c == ';') {
                advance()
                break
            }

            if (c == '{') {
                advance() // consume '{'
                children = parseNodes()
                skipWhitespaceAndComments()
                if (pos < input.length && peek() == '}') {
                    advance() // consume '}'
                }
                // After closing brace, consume optional semicolon and newline
                skipInlineWhitespace()
                if (pos < input.length && (peek() == ';' || peek() == '\n' || peek() == '\r')) {
                    advance()
                }
                break
            }

            if (c == '}') {
                break
            }

            // Try to parse property (identifier=value) or argument
            // Property keys are simple identifiers (no dots/colons)
            val saved = pos
            val ident = tryParseIdentifier()
            if (ident != null && pos < input.length && peek() == '=') {
                advance() // consume '='
                val value = parseValue()
                properties[ident] = value
            } else {
                // Not a property, reset and parse as value/argument
                pos = saved
                val value = parseValue()
                arguments.add(value)
            }
        }

        return KdlNode(name, arguments, properties, children)
    }

    private fun parseNodeName(): String? {
        skipWhitespaceAndComments()
        if (pos >= input.length) return null
        return if (peek() == '"') {
            parseQuotedString()
        } else {
            parseIdentifier()
        }
    }

    private fun parseValue(): KdlValue {
        skipInlineWhitespace()
        if (pos >= input.length) return KdlValue.KdlNull

        return when {
            peek() == '"' -> KdlValue.KdlString(parseQuotedString())
            input.startsWith("true", pos) && !isBareValueChar(charAtOrNull(pos + 4)) -> {
                pos += 4
                KdlValue.KdlBoolean(true)
            }
            input.startsWith("false", pos) && !isBareValueChar(charAtOrNull(pos + 5)) -> {
                pos += 5
                KdlValue.KdlBoolean(false)
            }
            input.startsWith("null", pos) && !isBareValueChar(charAtOrNull(pos + 4)) -> {
                pos += 4
                KdlValue.KdlNull
            }
            peek() == '-' || peek() == '+' || peek().isDigit() -> {
                // Could be a number or a bare string starting with digit/sign (like version "3.17.0")
                // FIXME: Catching every Exception from parseNumber hides real bugs (NumberFormatException
                //  on malformed literals that should surface as parse errors). Distinguish "not a number"
                //  from "broken number" — lookahead to decide before calling parseNumber, and only fall
                //  back to bare-value on the former.
                val saved = pos
                try {
                    val num = parseNumber()
                    // If followed by bare-value chars like '.', ':', it's actually a bare string
                    if (pos < input.length && isBareValueChar(peek()) && peek() != ' ') {
                        pos = saved
                        KdlValue.KdlString(parseBareValue())
                    } else {
                        num
                    }
                } catch (_: Exception) {
                    pos = saved
                    KdlValue.KdlString(parseBareValue())
                }
            }
            peek().isLetter() || peek() == '_' -> {
                // Bare string value (may contain dots, colons, slashes, etc.)
                KdlValue.KdlString(parseBareValue())
            }
            else -> {
                throw IllegalArgumentException("Unexpected character '${peek()}' at position $pos")
            }
        }
    }

    private fun parseNumber(): KdlValue {
        val start = pos
        if (peek() == '-' || peek() == '+') advance()

        // Handle hex, octal, binary prefixes
        if (pos < input.length && peek() == '0' && pos + 1 < input.length) {
            when (input[pos + 1]) {
                'x', 'X' -> {
                    pos += 2
                    while (pos < input.length && (peek().isDigit() || peek() in 'a'..'f' || peek() in 'A'..'F' || peek() == '_')) advance()
                    val text = input.substring(start, pos).replace("_", "")
                    return KdlValue.KdlInt(Long.decode(text))
                }
                'o', 'O' -> {
                    pos += 2
                    while (pos < input.length && (peek() in '0'..'7' || peek() == '_')) advance()
                    val text = input.substring(start, pos).replace("_", "")
                    val negative = text.startsWith("-")
                    val digits = text.removePrefix("-").removePrefix("+").removePrefix("0o").removePrefix("0O")
                    val value = digits.toLong(8)
                    return KdlValue.KdlInt(if (negative) -value else value)
                }
                'b', 'B' -> {
                    pos += 2
                    while (pos < input.length && (peek() == '0' || peek() == '1' || peek() == '_')) advance()
                    val text = input.substring(start, pos).replace("_", "")
                    val negative = text.startsWith("-")
                    val digits = text.removePrefix("-").removePrefix("+").removePrefix("0b").removePrefix("0B")
                    val value = digits.toLong(2)
                    return KdlValue.KdlInt(if (negative) -value else value)
                }
            }
        }

        while (pos < input.length && (peek().isDigit() || peek() == '_')) advance()

        var isFloat = false
        if (pos < input.length && peek() == '.') {
            isFloat = true
            advance()
            while (pos < input.length && (peek().isDigit() || peek() == '_')) advance()
        }
        if (pos < input.length && (peek() == 'e' || peek() == 'E')) {
            isFloat = true
            advance()
            if (pos < input.length && (peek() == '+' || peek() == '-')) advance()
            while (pos < input.length && (peek().isDigit() || peek() == '_')) advance()
        }

        val text = input.substring(start, pos).replace("_", "")
        return if (isFloat) {
            KdlValue.KdlFloat(text.toDouble())
        } else {
            KdlValue.KdlInt(text.toLong())
        }
    }

    private fun parseQuotedString(): String {
        advance() // consume opening '"'
        val sb = StringBuilder()
        while (pos < input.length && peek() != '"') {
            if (peek() == '\\') {
                advance()
                if (pos < input.length) {
                    when (peek()) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        '\\' -> sb.append('\\')
                        '"' -> sb.append('"')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            advance() // consume 'u'
                            if (pos < input.length && peek() == '{') {
                                advance() // consume '{'
                                val hexStart = pos
                                while (pos < input.length && peek() != '}') advance()
                                val hex = input.substring(hexStart, pos)
                                if (pos < input.length) advance() // consume '}'
                                sb.appendCodePoint(hex.toInt(16))
                                continue
                            }
                        }
                        else -> {
                            sb.append('\\')
                            sb.append(peek())
                        }
                    }
                    advance()
                }
            } else {
                sb.append(peek())
                advance()
            }
        }
        if (pos < input.length) advance() // consume closing '"'
        return sb.toString()
    }

    private fun parseIdentifier(): String {
        val start = pos
        if (pos < input.length && (peek().isLetter() || peek() == '_')) {
            advance()
            while (pos < input.length && isIdentChar(peek())) advance()
        }
        if (pos == start) {
            throw IllegalArgumentException("Expected identifier at position $pos")
        }
        return input.substring(start, pos)
    }

    private fun tryParseIdentifier(): String? {
        if (pos >= input.length) return null
        if (!(peek().isLetter() || peek() == '_')) return null
        val start = pos
        advance()
        while (pos < input.length && isIdentChar(peek())) advance()
        return input.substring(start, pos)
    }

    private fun parseBareValue(): String {
        val start = pos
        while (pos < input.length && isBareValueChar(peek())) advance()
        if (pos == start) {
            throw IllegalArgumentException("Expected value at position $pos")
        }
        return input.substring(start, pos)
    }

    private fun isIdentChar(c: Char?): Boolean =
        c != null && (c.isLetterOrDigit() || c == '_' || c == '-')

    private fun isBareValueChar(c: Char?): Boolean =
        c != null && (c.isLetterOrDigit() || c == '_' || c == '-' || c == '.' || c == ':' || c == '/' || c == '+')

    private fun charAtOrNull(index: Int): Char? =
        if (index in input.indices) input[index] else null

    // TODO: skipWhitespaceAndComments and skipInlineWhitespace share ~20 lines of comment-handling
    //  logic. Extract a `skipComment()` helper and have both call it to avoid future drift.
    private fun skipWhitespaceAndComments() {
        while (pos < input.length) {
            when {
                peek().isWhitespace() -> advance()
                input.startsWith("//", pos) -> {
                    while (pos < input.length && peek() != '\n') advance()
                }
                input.startsWith("/*", pos) -> {
                    pos += 2
                    var depth = 1
                    while (pos < input.length && depth > 0) {
                        if (input.startsWith("/*", pos)) {
                            depth++
                            pos += 2
                        } else if (input.startsWith("*/", pos)) {
                            depth--
                            pos += 2
                        } else {
                            advance()
                        }
                    }
                }
                else -> break
            }
        }
    }

    private fun skipInlineWhitespace() {
        while (pos < input.length) {
            when {
                peek() == ' ' || peek() == '\t' -> advance()
                input.startsWith("//", pos) -> {
                    while (pos < input.length && peek() != '\n') advance()
                }
                input.startsWith("/*", pos) -> {
                    pos += 2
                    var depth = 1
                    while (pos < input.length && depth > 0) {
                        if (input.startsWith("/*", pos)) {
                            depth++
                            pos += 2
                        } else if (input.startsWith("*/", pos)) {
                            depth--
                            pos += 2
                        } else {
                            advance()
                        }
                    }
                }
                else -> break
            }
        }
    }

    private fun peek(): Char = input[pos]
    private fun advance() { pos++ }
}
