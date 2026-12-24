package org.f00.timetogo.exception

class ConflictException(
    override val message: String? = "ConflictException",
) : RuntimeException(message)
