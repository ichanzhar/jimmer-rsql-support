package com.github.ichanzhar.rsql.jimmer.exception

/** The query is not valid RSQL. [position] is the zero-based index where parsing stopped. */
public class RsqlParseException(
    message: String,
    public val position: Int,
) : JimmerRsqlSupportException("$message at position $position")
