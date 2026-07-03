package org.f00.timetogo.exception

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus

class GlobalExceptionHandlerTest {
    private val handler = GlobalExceptionHandler()

    @Test
    fun `maps CustomException to a 400 with its message`() {
        val response = handler.handleCustomException(CustomException("장소를 찾을 수 없어요."))

        assertEquals(HttpStatus.BAD_REQUEST, response.statusCode)
        assertEquals("장소를 찾을 수 없어요.", response.body?.message)
    }

    @Test
    fun `falls back to a default message when the exception carries none`() {
        val response = handler.handleCustomException(CustomException(null))

        assertEquals(HttpStatus.BAD_REQUEST, response.statusCode)
        assertEquals("CustomException", response.body?.message)
    }
}
