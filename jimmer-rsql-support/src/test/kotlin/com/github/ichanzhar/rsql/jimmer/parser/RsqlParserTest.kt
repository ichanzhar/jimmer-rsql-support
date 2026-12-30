package com.github.ichanzhar.rsql.jimmer.parser

import com.github.ichanzhar.rsql.jimmer.RsqlOperation
import com.github.ichanzhar.rsql.jimmer.exception.RsqlParseException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RsqlParserTest {
    private val parser = RsqlParser(RsqlOperation.entries.map { it.operator }.toSet())

    private fun parse(query: String): RsqlNode = parser.parse(query)

    private fun cmp(
        selector: String,
        operation: RsqlOperation,
        vararg arguments: String,
    ): RsqlNode = RsqlNode.Comparison(selector, operation.operator, arguments.toList())

    private fun eq(
        selector: String,
        argument: String,
    ): RsqlNode = cmp(selector, RsqlOperation.EQUAL, argument)

    @Test
    fun `and binds tighter than or`() {
        val expected = RsqlNode.Or(listOf(eq("a", "1"), RsqlNode.And(listOf(eq("b", "2"), eq("c", "3")))))
        assertEquals(expected, parse("a==1,b==2;c==3"))
        assertEquals(expected, parse("a==1 or b==2 and c==3"))
    }

    @Test
    fun `parentheses override precedence`() {
        val expected = RsqlNode.And(listOf(RsqlNode.Or(listOf(eq("a", "1"), eq("b", "2"))), eq("c", "3")))
        assertEquals(expected, parse("(a==1,b==2);c==3"))
        assertEquals(parse("a==1"), parse("((a==1))"))
    }

    @Test
    fun `alternative symbol resolves to the same operator`() {
        assertEquals(parse("a=gt=1"), parse("a>1"))
        assertEquals(cmp("a", RsqlOperation.GREATER_THAN, "1"), parse("a>1"))
    }

    @Test
    fun `multi value arguments in both forms`() {
        val expected = cmp("a", RsqlOperation.IN, "1", "x y", "")
        assertEquals(expected, parse("""a=in=(1,'x y',"")"""))
        assertEquals(expected, parse("a =in= ( 1 or 'x y' or '' )"))
    }

    @Test
    fun `quoted arguments`() {
        assertEquals(eq("a", "(),;=<>! ~"), parse("a=='(),;=<>! ~'"))
        assertEquals(eq("a", "it's"), parse("""a=="it's""""))
        assertEquals(eq("a", """say "hi""""), parse("""a=='say "hi"'"""))
        assertEquals(eq("a", "it's"), parse("""a=='it\'s'"""))
        assertEquals(eq("a", """say "hi""""), parse("""a=="say \"hi\"""""))
        assertEquals(eq("a", """a\b"""), parse("""a=='a\\b'"""))
    }

    @Test
    fun `keywords inside selectors and arguments are not tokens`() {
        assertEquals(
            RsqlNode.And(listOf(eq("order", "and"), eq("android", "or"))),
            parse("order==and and android==or"),
        )
    }

    @Test
    fun `blanks around every token are skipped`() {
        assertEquals(
            parse("(a==1;b!=2),c=in=(3,4)"),
            parse("  (  a  ==  1  ;  b  !=  2  )  ,  c  =in=  (  3  ,  4  )  "),
        )
    }

    @Test
    fun `nesting depth is limited`() {
        val nested = { depth: Int -> "(".repeat(depth) + "a==1" + ")".repeat(depth) }
        assertEquals(eq("a", "1"), parse(nested(64)))
        assertEquals(64, assertFailsWith<RsqlParseException> { parse(nested(65)) }.position)
        assertFailsWith<RsqlParseException> { parse(nested(100_000)) }
    }

    @Test
    fun `operators sharing a symbol are rejected`() {
        assertFailsWith<IllegalArgumentException> {
            RsqlParser(setOf(RsqlOperator("=a=", "<"), RsqlOperator("=b=", "<")))
        }
    }

    @Test
    fun `invalid symbol is rejected`() {
        assertFailsWith<IllegalArgumentException> { RsqlOperator("=a1=") }
    }

    @Test
    fun `parse errors report the position`() {
        mapOf(
            "" to 0,
            "a" to 1,
            "a==" to 3,
            "==1" to 0,
            "\n==1" to 0,
            "a=1" to 1,
            "a=foo=1" to 1,
            "a==1 b==2" to 5,
            "a==1;" to 5,
            "(a==1" to 5,
            "a==1)" to 4,
            "a==(1,2)" to 1,
            "a=in=()" to 6,
            "a=in=(1,)" to 8,
            "a=='1" to 3,
            "a==1~" to 4,
        ).forEach { (query, position) ->
            assertEquals(
                position,
                assertFailsWith<RsqlParseException>(query) { parse(query) }.position,
                "position for '$query'",
            )
        }
    }
}
