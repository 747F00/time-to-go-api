package org.f00.timetogo.exception

import graphql.ErrorClassification
import graphql.GraphQLError
import graphql.language.SourceLocation

abstract class GraphqlException(
    @JvmField
    @Suppress("INAPPLICABLE_JVM_FIELD")
    override val message: String?,
) : GraphQLError, RuntimeException(message) {
    override fun getMessage(): String? = message

    override fun getLocations(): MutableList<SourceLocation>? = null

    override fun getErrorType(): ErrorClassification? = null

    override fun getExtensions(): MutableMap<String, Any> {
        return mutableMapOf(
            Pair("exception", this.javaClass.simpleName),
        )
    }
}
