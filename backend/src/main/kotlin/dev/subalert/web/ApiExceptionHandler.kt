package dev.subalert.web

import jakarta.validation.ConstraintViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

class NotFoundException(message: String) : RuntimeException(message)

class BadRequestException(message: String) : RuntimeException(message)

class ConflictException(message: String) : RuntimeException(message)

@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler(NotFoundException::class)
    fun notFound(e: NotFoundException) = problem(HttpStatus.NOT_FOUND, e.message)

    @ExceptionHandler(BadRequestException::class)
    fun badRequest(e: BadRequestException) = problem(HttpStatus.BAD_REQUEST, e.message)

    @ExceptionHandler(ConflictException::class)
    fun conflict(e: ConflictException) = problem(HttpStatus.CONFLICT, e.message)

    @ExceptionHandler(BadCredentialsException::class)
    fun badCredentials() = problem(HttpStatus.UNAUTHORIZED, "Invalid username or password")

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun invalid(e: MethodArgumentNotValidException): ProblemDetail {
        val errors = e.bindingResult.fieldErrors.associate { it.field to (it.defaultMessage ?: "is invalid") } +
            e.bindingResult.globalErrors.associate { it.objectName to (it.defaultMessage ?: "is invalid") }
        return problem(HttpStatus.BAD_REQUEST, "Validation failed").apply { setProperty("errors", errors) }
    }

    @ExceptionHandler(ConstraintViolationException::class)
    fun constraintViolation(e: ConstraintViolationException) = problem(HttpStatus.BAD_REQUEST, e.message)

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun unreadable() = problem(HttpStatus.BAD_REQUEST, "Malformed request body or missing required fields")

    private fun problem(status: HttpStatus, detail: String?) =
        ProblemDetail.forStatusAndDetail(status, detail ?: status.reasonPhrase)
}
