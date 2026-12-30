package com.github.ichanzhar.rsql.jimmer.utils

import com.github.ichanzhar.rsql.jimmer.ParserContext
import com.github.ichanzhar.rsql.jimmer.parser.RsqlParser

public object RsqlParserFactory {
    public fun instance(context: ParserContext? = null): RsqlParser {
        if (context == ParserContext.POSTGRESQL) {
            RsqlOperationsRegistry.initDefaultPostgresOperation()
        }
        return RsqlOperationsRegistry.parser
    }
}
