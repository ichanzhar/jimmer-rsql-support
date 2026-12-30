package com.github.ichanzhar.rsql.jimmer.utils

import com.github.ichanzhar.rsql.jimmer.RsqlOperation
import com.github.ichanzhar.rsql.jimmer.operations.EqualCiProcessor
import com.github.ichanzhar.rsql.jimmer.operations.EqualProcessor
import com.github.ichanzhar.rsql.jimmer.operations.GtProcessor
import com.github.ichanzhar.rsql.jimmer.operations.GteProcessor
import com.github.ichanzhar.rsql.jimmer.operations.InProcessor
import com.github.ichanzhar.rsql.jimmer.operations.IsEmptyProcessor
import com.github.ichanzhar.rsql.jimmer.operations.IsNullProcessor
import com.github.ichanzhar.rsql.jimmer.operations.JsonEqualProcessor
import com.github.ichanzhar.rsql.jimmer.operations.JsonbEqualProcessor
import com.github.ichanzhar.rsql.jimmer.operations.LtProcessor
import com.github.ichanzhar.rsql.jimmer.operations.LteProcessor
import com.github.ichanzhar.rsql.jimmer.operations.NotEqualProcessor
import com.github.ichanzhar.rsql.jimmer.operations.NotInProcessor
import com.github.ichanzhar.rsql.jimmer.operations.Params
import com.github.ichanzhar.rsql.jimmer.operations.Processor
import com.github.ichanzhar.rsql.jimmer.parser.RsqlOperator
import com.github.ichanzhar.rsql.jimmer.parser.RsqlParser
import java.util.concurrent.atomic.AtomicReference

public typealias ProcessorParamsBuilder = (Params) -> Processor

public object RsqlOperationsRegistry {
    private class State(
        val processors: Map<RsqlOperator, ProcessorParamsBuilder>,
    ) {
        val parser: RsqlParser = RsqlParser(processors.keys)
    }

    private val postgresDefaults: Map<RsqlOperator, ProcessorParamsBuilder> =
        mapOf(
            RsqlOperation.JSON_EQ.operator to { JsonEqualProcessor(it) },
            RsqlOperation.JSONB_EQ.operator to { JsonbEqualProcessor(it) },
        )

    private val state: AtomicReference<State> =
        AtomicReference(
            State(
                mapOf(
                    RsqlOperation.EQUAL.operator to { EqualProcessor(it) },
                    RsqlOperation.NOT_EQUAL.operator to { NotEqualProcessor(it) },
                    RsqlOperation.GREATER_THAN.operator to { GtProcessor(it) },
                    RsqlOperation.GREATER_THAN_OR_EQUAL.operator to { GteProcessor(it) },
                    RsqlOperation.LESS_THAN.operator to { LtProcessor(it) },
                    RsqlOperation.LESS_THAN_OR_EQUAL.operator to { LteProcessor(it) },
                    RsqlOperation.IN.operator to { InProcessor(it) },
                    RsqlOperation.NOT_IN.operator to { NotInProcessor(it) },
                    RsqlOperation.IS_NULL.operator to { IsNullProcessor(it) },
                    RsqlOperation.EQUAL_CI.operator to { EqualCiProcessor(it) },
                    RsqlOperation.IS_EMPTY.operator to { IsEmptyProcessor(it) },
                ),
            ),
        )

    private val current: State
        get() = state.get()

    public val operationProcessors: Map<RsqlOperator, ProcessorParamsBuilder>
        get() = current.processors.toMap()

    public val operations: Set<RsqlOperator>
        get() = current.processors.keys.toSet()

    internal val parser: RsqlParser
        get() = current.parser

    internal fun processorFor(operator: RsqlOperator): ProcessorParamsBuilder? = current.processors[operator]

    public fun registerOperation(
        operator: RsqlOperator,
        processor: ProcessorParamsBuilder,
    ) {
        state.updateAndGet { State(it.processors - operator + (operator to processor)) }
    }

    internal fun restore(processors: Map<RsqlOperator, ProcessorParamsBuilder>) {
        state.set(State(processors))
    }

    public fun initDefaultPostgresOperation() {
        state.updateAndGet { previous ->
            postgresDefaults
                .filterKeys { it !in previous.processors }
                .takeIf { it.isNotEmpty() }
                ?.let { State(previous.processors + it) }
                ?: previous
        }
    }
}
