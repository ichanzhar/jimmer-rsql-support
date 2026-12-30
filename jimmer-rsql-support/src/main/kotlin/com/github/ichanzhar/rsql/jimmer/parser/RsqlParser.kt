package com.github.ichanzhar.rsql.jimmer.parser

import com.github.ichanzhar.rsql.jimmer.exception.RsqlParseException

/**
 * Single-pass recursive descent RSQL parser. Immutable and thread-safe.
 *
 * or         = and { ("," | " or ") and }
 * and        = constraint { (";" | " and ") constraint }
 * constraint = "(" or ")" | selector operator arguments
 * arguments  = "(" argument { ("," | " or ") argument } ")" | argument
 * argument   = unreserved | "'" chars "'" | '"' chars '"'
 *
 * @param maxDepth limit on nested parentheses, so hostile input cannot overflow the stack.
 */
public class RsqlParser(
    operators: Set<RsqlOperator>,
    private val maxDepth: Int = 64,
) {
    private val symbols: Array<String>
    private val operators: Array<RsqlOperator>

    init {
        val bySymbol = LinkedHashMap<String, RsqlOperator>()
        for (operator in operators) {
            for (symbol in operator.symbols) {
                val previous = bySymbol.put(symbol, operator)
                require(previous == null || previous == operator) {
                    "Operators '$previous' and '$operator' share the symbol '$symbol'"
                }
            }
        }
        this.symbols = bySymbol.keys.toTypedArray()
        this.operators = bySymbol.values.toTypedArray()
    }

    /** @throws RsqlParseException if [query] is not valid RSQL. */
    public fun parse(query: String): RsqlNode = Cursor(query).parse()

    private inner class Cursor(
        private val source: String,
    ) {
        private var position = 0

        fun parse(): RsqlNode {
            val node = or(0)
            skipBlanks()
            if (position < source.length) fail("Unexpected '${source[position]}'")
            return node
        }

        private fun or(depth: Int): RsqlNode {
            val first = and(depth)
            if (!eat(',', " or ")) return first
            val children = arrayListOf(first)
            do children += and(depth) while (eat(',', " or "))
            return RsqlNode.Or(children)
        }

        private fun and(depth: Int): RsqlNode {
            val first = constraint(depth)
            if (!eat(';', " and ")) return first
            val children = arrayListOf(first)
            do children += constraint(depth) while (eat(';', " and "))
            return RsqlNode.And(children)
        }

        private fun constraint(depth: Int): RsqlNode {
            if (!eat('(')) return comparison()
            if (depth == maxDepth) fail("Parentheses nested deeper than $maxDepth", position - 1)
            val node = or(depth + 1)
            if (!eat(')')) fail("Expected ')'")
            return node
        }

        private fun comparison(): RsqlNode {
            val selector = unreserved("Expected a selector")
            if (selector.isBlank()) fail("Expected a selector", position - selector.length)
            skipBlanks()
            val start = position
            val operator = operator()
            val arguments = arguments()
            if (arguments.size > 1 && !operator.multiValue) {
                fail("Operator '$operator' takes one argument, got ${arguments.size}", start)
            }
            return RsqlNode.Comparison(selector, operator, arguments)
        }

        private fun operator(): RsqlOperator {
            val start = position
            var end = start + 1
            when (charAt(start)) {
                '=' -> {
                    while (charAt(end).let { it in 'a'..'z' || it in 'A'..'Z' }) end++
                    if (charAt(end++) != '=') fail("Expected an operator")
                }
                '!' -> if (charAt(end++) != '=') fail("Expected an operator")
                '<', '>' -> if (charAt(end) == '=') end++
                else -> fail("Expected an operator")
            }
            val length = end - start
            for (i in symbols.indices) {
                if (symbols[i].length == length && source.startsWith(symbols[i], start)) {
                    position = end
                    return operators[i]
                }
            }
            fail("Unknown operator '${source.substring(start, end)}'")
        }

        private fun arguments(): List<String> {
            if (!eat('(')) return listOf(argument())
            val arguments = arrayListOf(argument())
            while (eat(',', " or ")) arguments += argument()
            if (!eat(')')) fail("Expected ')'")
            return arguments
        }

        private fun argument(): String {
            skipBlanks()
            return when (val c = charAt(position)) {
                '\'', '"' -> quoted(c)
                else -> unreserved("Expected an argument")
            }
        }

        private fun unreserved(expected: String): String {
            skipBlanks()
            val start = position
            while (!isBoundary(position)) position++
            if (position == start) fail(expected)
            return source.substring(start, position)
        }

        private fun quoted(quote: Char): String {
            val start = position + 1
            val end = source.indexOf(quote, start)
            if (end < 0) fail("Unterminated quote")
            val escape = source.indexOf('\\', start, end)
            if (escape < 0) {
                position = end + 1
                return source.substring(start, end)
            }
            val value = StringBuilder(end - start + 16).append(source, start, escape)
            var i = escape
            while (i < source.length) {
                var c = source[i++]
                if (c == quote) {
                    position = i
                    return value.toString()
                }
                if (c == '\\') {
                    if (i == source.length) break
                    c = source[i++]
                }
                value.append(c)
            }
            fail("Unterminated quote")
        }

        /** Consumes [symbol] or, if given, its [word] form such as `" and "`. */
        private fun eat(
            symbol: Char,
            word: String? = null,
        ): Boolean {
            skipBlanks()
            when {
                charAt(position) == symbol -> position++
                word != null && source.startsWith(word, position) -> position += word.length
                else -> return false
            }
            return true
        }

        /** Stops before `" and "` and `" or "`, which are tokens. A tab counts as blank only when it stands alone. */
        private fun skipBlanks() {
            while (position < source.length) {
                when (source[position]) {
                    ' ' if !source.startsWith(" and ", position) && !source.startsWith(" or ", position) -> position++
                    '\t' if isBoundary(position + 1) -> position++
                    else -> return
                }
            }
        }

        /** NUL past the end; harmless, because no caller tests for NUL. */
        private fun charAt(index: Int): Char = if (index < source.length) source[index] else '\u0000'

        private fun isBoundary(index: Int): Boolean = index >= source.length || isReserved(source[index])

        private fun fail(
            message: String,
            at: Int = position,
        ): Nothing = throw RsqlParseException(message, at)
    }

    private companion object {
        /** Every reserved character except `~` is below 64, so one Long works as the lookup table. */
        val RESERVED: Long = "\"'();,=<>! ".fold(0L) { mask, c -> mask or (1L shl c.code) }

        fun isReserved(c: Char): Boolean = if (c.code < 64) (RESERVED ushr c.code) and 1L != 0L else c == '~'

        /** `String.indexOf(ch, begin, end)` from JDK 21: a vectorised search that stops at [end]. */
        @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
        fun String.indexOf(
            char: Char,
            start: Int,
            end: Int,
        ): Int = (this as java.lang.String).indexOf(char.code, start, end)
    }
}
