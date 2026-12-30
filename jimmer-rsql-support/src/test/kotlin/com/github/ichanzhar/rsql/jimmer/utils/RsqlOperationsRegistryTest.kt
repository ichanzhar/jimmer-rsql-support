package com.github.ichanzhar.rsql.jimmer.utils

import com.github.ichanzhar.rsql.jimmer.ParserContext
import com.github.ichanzhar.rsql.jimmer.RsqlOperation
import com.github.ichanzhar.rsql.jimmer.exception.RsqlParseException
import com.github.ichanzhar.rsql.jimmer.operations.Processor
import com.github.ichanzhar.rsql.jimmer.parser.RsqlNode
import com.github.ichanzhar.rsql.jimmer.parser.RsqlOperator
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class RsqlOperationsRegistryTest {
    private val saved = RsqlOperationsRegistry.operationProcessors

    private val custom: ProcessorParamsBuilder = { Processor { null } }

    @AfterTest
    fun restore() = RsqlOperationsRegistry.restore(saved)

    @Test
    fun `overriding an operator with different alternatives takes effect in the next parser`() {
        val override = RsqlOperator("=eqci=", "=ci=")
        assertFailsWith<RsqlParseException> { RsqlParserFactory.instance().parse("a=ci=x") }

        RsqlOperationsRegistry.registerOperation(override, custom)

        val node = RsqlParserFactory.instance().parse("a=ci=x")
        assertEquals(RsqlNode.Comparison("a", RsqlOperation.EQUAL_CI.operator, listOf("x")), node)
        assertEquals(listOf("=eqci=", "=ci="), (node as RsqlNode.Comparison).operator.symbols)
        assertSame(custom, RsqlOperationsRegistry.operationProcessors[override])
    }

    @Test
    fun `user registered json operator survives the postgres context`() {
        val override = RsqlOperator("=jsoneq=", "=jq=")
        RsqlOperationsRegistry.registerOperation(override, custom)

        val parser = RsqlParserFactory.instance(ParserContext.POSTGRESQL)

        assertSame(custom, RsqlOperationsRegistry.operationProcessors[RsqlOperation.JSON_EQ.operator])
        assertEquals(
            listOf("=jsoneq=", "=jq="),
            RsqlOperationsRegistry.operations.first { it == override }.symbols,
        )
        parser.parse("a=jq=x")
        parser.parse("a=jsonbeq=x")
    }
}
