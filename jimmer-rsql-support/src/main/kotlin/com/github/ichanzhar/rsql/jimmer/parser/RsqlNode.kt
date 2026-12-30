package com.github.ichanzhar.rsql.jimmer.parser

/** RSQL syntax tree. Sealed, so a `when` over it is exhaustive without an `else` branch. */
public sealed interface RsqlNode {
    public data class And(
        public val children: List<RsqlNode>,
    ) : RsqlNode

    public data class Or(
        public val children: List<RsqlNode>,
    ) : RsqlNode

    /** [arguments] is never empty, and has exactly one item unless [operator] is multi-value. */
    public data class Comparison(
        public val selector: String,
        public val operator: RsqlOperator,
        public val arguments: List<String>,
    ) : RsqlNode
}
