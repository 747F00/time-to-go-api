package org.f00.timetogo.exception

class CustomException(
    override val message: String? = "CustomException",
) : RuntimeException(message)
