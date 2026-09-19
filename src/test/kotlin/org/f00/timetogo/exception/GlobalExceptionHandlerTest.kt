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

    @Test
    fun `maps ConflictException to a 409 with its message`() {
        val response = handler.handleConflictException(ConflictException("이미 진행 중인 여정이 있어요."))

        assertEquals(HttpStatus.CONFLICT, response.statusCode)
        assertEquals("이미 진행 중인 여정이 있어요.", response.body?.message)
    }

    @Test
    fun `falls back to a default message when the conflict carries none`() {
        val response = handler.handleConflictException(ConflictException(null))

        assertEquals(HttpStatus.CONFLICT, response.statusCode)
        assertEquals("ConflictException", response.body?.message)
    }
}
