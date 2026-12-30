package com.github.ichanzhar.rsql.jimmer

import com.github.ichanzhar.rsql.jimmer.parser.RsqlOperator

public enum class RsqlOperation(
    public val operator: RsqlOperator,
    public val context: ParserContext,
) {
    /** Equality, `*` wildcards translate to SQL LIKE: `title==Kotlin`, `title==*SQL*`. */
    EQUAL(RsqlOperator("=="), ParserContext.COMMON),

    /** Inequality, `*` wildcards translate to SQL NOT LIKE: `title!=Kotlin`, `title!=*SQL*`. */
    NOT_EQUAL(RsqlOperator("!="), ParserContext.COMMON),

    /** Greater than: `year>2000`. */
    GREATER_THAN(RsqlOperator("=gt=", ">"), ParserContext.COMMON),

    /** Greater than or equal: `year>=2000`. */
    GREATER_THAN_OR_EQUAL(RsqlOperator("=ge=", ">="), ParserContext.COMMON),

    /** Less than: `year<2000`. */
    LESS_THAN(RsqlOperator("=lt=", "<"), ParserContext.COMMON),

    /** Less than or equal: `year<=2000`. */
    LESS_THAN_OR_EQUAL(RsqlOperator("=le=", "<="), ParserContext.COMMON),

    /** Membership: `year=in=(2000,2001)`. */
    IN(RsqlOperator("=in=", multiValue = true), ParserContext.COMMON),

    /** Exclusion: `year=out=(2000,2001)`. */
    NOT_IN(RsqlOperator("=out=", multiValue = true), ParserContext.COMMON),

    /** Null check: `rating=isNull=true` or `rating=isNull=false`. */
    IS_NULL(RsqlOperator("=isNull="), ParserContext.COMMON),

    /** Case insensitive equality: `lastName=eqci=smith`. */
    EQUAL_CI(RsqlOperator("=eqci="), ParserContext.COMMON),

    /** Empty collection check: `reviews=isEmpty=true` or `reviews=isEmpty=false`. */
    IS_EMPTY(RsqlOperator("=isEmpty="), ParserContext.COMMON),

    /** PostgreSQL jsonb path equality, argument is `path|value`: `attributes=jsonbeq=color|red`. */
    JSONB_EQ(RsqlOperator("=jsonbeq="), ParserContext.POSTGRESQL),

    /** PostgreSQL json path equality, argument is `path|value`: `attributes=jsoneq=color|red`. */
    JSON_EQ(RsqlOperator("=jsoneq="), ParserContext.POSTGRESQL),
    ;

    public companion object {
        public fun from(operator: RsqlOperator): RsqlOperation? = entries.firstOrNull { it.operator === operator }
    }
}
