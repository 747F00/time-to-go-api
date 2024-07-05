package org.f00.timetogo.exception

import graphql.ErrorClassification

class CustomException(
    @JvmField
    @Suppress("INAPPLICABLE_JVM_FIELD")
    override val message: String? = "CustomException",
) : GraphqlException(message) {
    override fun getMessage(): String? {
        return super.getMessage()
    }

    override fun getErrorType(): ErrorClassification {
        return ErrorType.CustomException
    }
}
