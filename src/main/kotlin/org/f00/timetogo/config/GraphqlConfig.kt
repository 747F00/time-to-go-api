package org.f00.timetogo.config

import graphql.GraphQLError
import graphql.schema.DataFetchingEnvironment
import org.f00.timetogo.exception.CustomException
import org.springframework.context.annotation.Configuration
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter

@Configuration
class GraphqlConfig : DataFetcherExceptionResolverAdapter() {
    override fun resolveToSingleError(
        ex: Throwable,
        env: DataFetchingEnvironment,
    ): GraphQLError? {
        return when (ex) {
            is CustomException -> CustomException(ex.message)
            else -> super.resolveToSingleError(ex, env)
        }
    }
}
