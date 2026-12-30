package com.github.ichanzhar.rsql.jimmer.parser

/**
 * Comparison operator, identified by its primary [symbol].
 *
 * @param symbol primary symbol: `=letters=`, `!=`, `<`, `<=`, `>` or `>=`.
 * @param alternatives other spellings of the same operator.
 * @param multiValue whether the operator accepts more than one argument.
 */
public class RsqlOperator(
    public val symbol: String,
    vararg alternatives: String,
    public val multiValue: Boolean = false,
) {
    public val symbols: List<String> = listOf(symbol, *alternatives)

    init {
        symbols.forEach { require(SYMBOL.matches(it)) { "Invalid operator symbol '$it'" } }
    }

    override fun equals(other: Any?): Boolean = other is RsqlOperator && symbol == other.symbol

    override fun hashCode(): Int = symbol.hashCode()

    override fun toString(): String = symbol

    private companion object {
        val SYMBOL = Regex("=[a-zA-Z]*=|[><]=?|!=")
    }
}
