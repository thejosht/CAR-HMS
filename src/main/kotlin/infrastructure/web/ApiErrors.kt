package infrastructure.web

import application.services.ExternalServiceUnavailable
import domain.shared.RejectionKind
import domain.shared.RequestRejected
import org.slf4j.LoggerFactory
import org.springframework.dao.DuplicateKeyException
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.resource.NoResourceFoundException

data class ApiError(val code: String, val message: String)

@RestControllerAdvice
class ApiErrors {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(RequestRejected::class)
    fun rejected(error: RequestRejected): ResponseEntity<ApiError> {
        val status = when (error.kind) {
            RejectionKind.INVALID_REQUEST -> 400
            RejectionKind.UNAUTHENTICATED -> 401
            RejectionKind.FORBIDDEN -> 403
            RejectionKind.NOT_FOUND -> 404
            RejectionKind.CONFLICT -> 409
            RejectionKind.SERVICE_UNAVAILABLE -> 503
        }
        return response(status, error.kind.name, error.reason.replaceFirstChar { it.uppercase() } + ".")
    }

    @ExceptionHandler(
        HttpMessageNotReadableException::class, MethodArgumentTypeMismatchException::class,
        MissingServletRequestParameterException::class, HttpMediaTypeNotSupportedException::class,
    )
    fun invalid() = response(400, "INVALID_REQUEST", "Invalid or missing request details.")

    @ExceptionHandler(NoResourceFoundException::class)
    fun missing() = response(404, "NOT_FOUND", "This route is not available.")

    @ExceptionHandler(DuplicateKeyException::class)
    fun duplicate() = response(409, "CONFLICT", "This record already exists.")

    @ExceptionHandler(ExternalServiceUnavailable::class)
    fun unavailable() = response(503, "SERVICE_UNAVAILABLE", "The requested service is unavailable.")

    @ExceptionHandler(Exception::class)
    fun unexpected(error: Exception): ResponseEntity<ApiError> {
        log.error("API request failed: {}", error.javaClass.simpleName)
        return response(500, "INTERNAL_ERROR", "Something went wrong.")
    }

    private fun response(status: Int, code: String, message: String) = ResponseEntity.status(status).body(ApiError(code, message))
}
